package cli

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"strings"
	"text/tabwriter"
	"unicode"
)

// Comparison y Evaluation contienen solo los datos que se muestran; --json conserva la respuesta completa.
type Comparison struct {
	Severity        string
	Changes         []Change
	PossibleRenames []struct {
		Method, Path, From, To string
		TypeChanged            bool
	}
}

type Change struct {
	Severity, Method, Path, Location, Explanation string
}

type Evaluation struct {
	Decision string
	Reasons  []string
	Risk     struct {
		Score int
		Level string
	}
	Comparison       Comparison
	AffectedServices []struct {
		Service struct{ Name, Project, Status string }
		Kind    string
		Path    []string
	}
	RecommendedTests []struct{ Consumer, Method, Path, Suite string }
}

var labels = map[string]string{
	"PASSED": "APROBADO", "WARNING": "APROBADO CON ADVERTENCIAS", "BLOCKED": "BLOQUEADO",
	"LOW": "bajo", "MEDIUM": "medio", "HIGH": "alto", "CRITICAL": "crítico",
	"ACTIVE": "en funcionamiento", "DEVELOPMENT": "en desarrollo", "RETIRED": "retirado",
	"CONFIRMED": "confirmado", "POTENTIAL": "posible", "TRANSITIVE": "indirecto",
}

var severities = map[string]string{
	"BREAKING": "Incompatible", "WARNING": "Advertencia", "COMPATIBLE": "Compatible",
}

func label(names map[string]string, value string) string {
	if name, ok := names[value]; ok {
		return name
	}
	return value
}

// clean evita que un dato de terceros altere la terminal o la tabla.
func clean(text string) string {
	return strings.Map(func(r rune) rune {
		if unicode.IsControl(r) || unicode.Is(unicode.Cf, r) {
			return ' '
		}
		return r
	}, text)
}

func finish(out io.Writer, code int, raw json.RawMessage, opts options, write func(io.Writer)) (int, error) {
	var buffer bytes.Buffer
	if opts.json {
		if err := json.Indent(&buffer, raw, "", "  "); err != nil {
			return ExitError, err
		}
		buffer.WriteByte('\n')
	} else {
		write(&buffer)
	}
	if _, err := out.Write(buffer.Bytes()); err != nil {
		return ExitError, fmt.Errorf("no se pudo escribir el resultado: %w", err)
	}
	return code, nil
}

func writeEvaluation(w io.Writer, service string, result Evaluation) {
	fmt.Fprintf(w, "%s: %s\n", clean(service), label(labels, result.Decision))
	fmt.Fprintf(w, "Riesgo: %d/100 (%s)\n", result.Risk.Score, clean(label(labels, result.Risk.Level)))
	writeList(w, "Motivos", result.Reasons)
	fmt.Fprintln(w)
	writeComparison(w, result.Comparison)

	if len(result.AffectedServices) > 0 {
		fmt.Fprintln(w, "\nServicios afectados")
		rows := [][]string{{"SERVICIO", "PROYECTO", "ESTADO", "IMPACTO", "CAMINO"}}
		for _, affected := range result.AffectedServices {
			rows = append(rows, []string{affected.Service.Name, affected.Service.Project,
				label(labels, affected.Service.Status), label(labels, affected.Kind), strings.Join(affected.Path, " → ")})
		}
		writeTable(w, rows)
	}
	if len(result.RecommendedTests) > 0 {
		fmt.Fprintln(w, "\nPruebas recomendadas")
		rows := [][]string{{"CONSUMIDOR", "OPERACIÓN", "SUITE"}}
		for _, test := range result.RecommendedTests {
			suite := test.Suite
			if suite == "" {
				suite = "sin suite registrada"
			}
			rows = append(rows, []string{test.Consumer, test.Method + " " + test.Path, suite})
		}
		writeTable(w, rows)
	}
}

func writeComparison(w io.Writer, result Comparison) {
	if len(result.Changes) == 0 {
		fmt.Fprintln(w, "No hay cambios de contrato.")
		return
	}
	fmt.Fprintln(w, "Cambios")
	rows := [][]string{{"SEVERIDAD", "OPERACIÓN", "UBICACIÓN", "EXPLICACIÓN"}}
	for _, severity := range []string{"BREAKING", "WARNING", "COMPATIBLE"} {
		for _, change := range result.Changes {
			if change.Severity == severity {
				rows = append(rows, []string{label(severities, severity), change.Method + " " + change.Path,
					change.Location, change.Explanation})
			}
		}
	}
	writeTable(w, rows)
	for _, rename := range result.PossibleRenames {
		detail := ""
		if rename.TypeChanged {
			detail = ", y también cambia de tipo"
		}
		fmt.Fprintf(w, "Posible cambio de nombre en %s: %s → %s%s\n",
			clean(rename.Method+" "+rename.Path), clean(rename.From), clean(rename.To), detail)
	}
}

func writeTable(w io.Writer, rows [][]string) {
	table := tabwriter.NewWriter(w, 0, 0, 2, ' ', 0)
	for _, row := range rows {
		for i, cell := range row {
			if i > 0 {
				fmt.Fprint(table, "\t")
			}
			fmt.Fprint(table, clean(cell))
		}
		fmt.Fprintln(table)
	}
	table.Flush()
}

func writeList(w io.Writer, title string, items []string) {
	if len(items) == 0 {
		return
	}
	fmt.Fprintf(w, "%s:\n", title)
	for _, item := range items {
		fmt.Fprintf(w, "  - %s\n", clean(item))
	}
}
