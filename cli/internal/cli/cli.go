// Package cli interpreta los argumentos, consulta la API y traduce el resultado a un código de salida.
package cli

import (
	"context"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"io"
	"os"
)

// Códigos de salida. ExitError nunca se confunde con un cambio aprobado.
const (
	ExitOK      = 0
	ExitBlocked = 1
	ExitError   = 2
)

const defaultURL = "http://127.0.0.1:8081"

const usage = `ContractGuard comprueba si un cambio de contrato OpenAPI rompe a otros servicios.

Uso:
  contractguard check --service <nombre> <contrato>   Anticipa la decisión para un servicio registrado
  contractguard diff <base> <propuesto>               Compara dos contratos
  contractguard version

Un contrato es un archivo, o - para leerlo de la entrada estándar.

Opciones:
  --url <dirección>   API de ContractGuard. También CONTRACTGUARD_URL. Por defecto, ` + defaultURL + `
  --json              Escribe el resultado completo en JSON

Código de salida:
  0  Se puede continuar, con o sin advertencias
  1  Bloqueado (check) o hay cambios incompatibles (diff)
  2  No se pudo comprobar
`

// Environment reúne lo que el comando toma del sistema, para poder sustituirlo en las pruebas.
type Environment struct {
	Stdin          io.Reader
	Stdout, Stderr io.Writer
	Getenv         func(string) string
	Version        string
}

type options struct {
	url, service string
	json         bool
	files        []string
}

// Run ejecuta el comando y devuelve su código de salida.
func Run(ctx context.Context, args []string, env Environment) int {
	code, err := dispatch(ctx, args, env)
	if err != nil {
		fmt.Fprintf(env.Stderr, "Error: %s\n", clean(err.Error()))
		var problem *Problem
		if errors.As(err, &problem) {
			writeList(env.Stderr, "Contrato", problem.Errors)
			writeList(env.Stderr, "Contrato base", problem.BaseErrors)
			writeList(env.Stderr, "Contrato propuesto", problem.HeadErrors)
		}
		return ExitError
	}
	return code
}

func dispatch(ctx context.Context, args []string, env Environment) (int, error) {
	if len(args) == 0 {
		return ExitError, errors.New("falta el comando; consulta contractguard help")
	}
	command := args[0]
	switch command {
	case "help", "-h", "--help":
		_, err := io.WriteString(env.Stdout, usage)
		return ExitOK, err
	case "version", "--version":
		_, err := fmt.Fprintln(env.Stdout, "contractguard", env.Version)
		return ExitOK, err
	case "check", "diff":
	default:
		return ExitError, fmt.Errorf("comando desconocido %q; consulta contractguard help", command)
	}

	opts, err := parse(command, args[1:], env)
	if errors.Is(err, flag.ErrHelp) {
		_, err := io.WriteString(env.Stdout, usage)
		return ExitOK, err
	}
	if err != nil {
		return ExitError, err
	}
	client, err := NewClient(opts.url)
	if err != nil {
		return ExitError, err
	}
	contracts, err := read(opts.files, env.Stdin)
	if err != nil {
		return ExitError, err
	}
	if command == "diff" {
		return diff(ctx, client, contracts, opts, env.Stdout)
	}
	return check(ctx, client, contracts[0], opts, env.Stdout)
}

// parse admite las opciones antes y después de los archivos.
func parse(command string, args []string, env Environment) (options, error) {
	opts := options{url: env.Getenv("CONTRACTGUARD_URL")}
	if opts.url == "" {
		opts.url = defaultURL
	}
	flags := flag.NewFlagSet(command, flag.ContinueOnError)
	flags.SetOutput(io.Discard)
	flags.StringVar(&opts.url, "url", opts.url, "")
	flags.BoolVar(&opts.json, "json", false, "")
	expected := 2
	if command == "check" {
		expected = 1
		flags.StringVar(&opts.service, "service", "", "")
	}
	for {
		if err := flags.Parse(args); err != nil {
			if errors.Is(err, flag.ErrHelp) {
				return opts, err
			}
			return opts, fmt.Errorf("opciones no válidas (%w); consulta contractguard help", err)
		}
		if flags.NArg() == 0 {
			break
		}
		opts.files = append(opts.files, flags.Arg(0))
		args = flags.Args()[1:]
	}
	if len(opts.files) != expected {
		return opts, fmt.Errorf("%s necesita %d contrato(s) y recibió %d", command, expected, len(opts.files))
	}
	if command == "check" && opts.service == "" {
		return opts, errors.New("falta --service con el nombre del servicio")
	}
	return opts, nil
}

func read(files []string, stdin io.Reader) ([]string, error) {
	contracts := make([]string, len(files))
	usedStdin := false
	for i, name := range files {
		var content []byte
		var err error
		if name == "-" {
			if usedStdin {
				return nil, errors.New("solo un contrato puede leerse de la entrada estándar")
			}
			usedStdin = true
			content, err = io.ReadAll(stdin)
		} else {
			content, err = os.ReadFile(name)
		}
		if err != nil {
			return nil, fmt.Errorf("no se pudo leer el contrato: %w", err)
		}
		contracts[i] = string(content)
	}
	return contracts, nil
}

func diff(ctx context.Context, client *Client, contracts []string, opts options, out io.Writer) (int, error) {
	raw, err := client.Compare(ctx, contracts[0], contracts[1])
	if err != nil {
		return ExitError, err
	}
	var result Comparison
	if err := decode(raw, &result); err != nil {
		return ExitError, err
	}
	code := ExitOK
	switch result.Severity {
	case "BREAKING":
		code = ExitBlocked
	case "WARNING", "COMPATIBLE":
	default:
		return ExitError, fmt.Errorf("la API devolvió una severidad desconocida: %q", result.Severity)
	}
	return finish(out, code, raw, opts, func(w io.Writer) { writeComparison(w, result) })
}

func check(ctx context.Context, client *Client, contract string, opts options, out io.Writer) (int, error) {
	id, err := client.ServiceID(ctx, opts.service)
	if err != nil {
		return ExitError, err
	}
	raw, err := client.Evaluate(ctx, id, contract)
	if err != nil {
		return ExitError, err
	}
	var result Evaluation
	if err := decode(raw, &result); err != nil {
		return ExitError, err
	}
	code := ExitOK
	switch result.Decision {
	case "BLOCKED":
		code = ExitBlocked
	case "PASSED", "WARNING":
	default:
		return ExitError, fmt.Errorf("la API devolvió una decisión desconocida: %q", result.Decision)
	}
	return finish(out, code, raw, opts, func(w io.Writer) { writeEvaluation(w, opts.service, result) })
}

func decode(raw json.RawMessage, target any) error {
	if err := json.Unmarshal(raw, target); err != nil {
		return fmt.Errorf("la API devolvió una respuesta inesperada: %w", err)
	}
	return nil
}
