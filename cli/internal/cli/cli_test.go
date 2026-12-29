package cli

import (
	"bytes"
	"context"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

const comparison = `{"severity":"BREAKING","changes":[
	{"severity":"COMPATIBLE","method":"GET","path":"/customers/{id}","location":"response.id","explanation":"Campo nuevo"},
	{"severity":"BREAKING","method":"GET","path":"/customers/{id}","location":"response.email","explanation":"La respuesta ya no incluye el campo"}],
	"possibleRenames":[{"method":"GET","path":"/customers/{id}","from":"response.customerId","to":"response.id","typeChanged":true}]}`

type reply struct {
	status int
	body   string
}

type call struct {
	path string
	body map[string]string
}

type result struct {
	code           int
	stdout, stderr string
}

// api simula ContractGuard: responde al catálogo y a la única operación que se prueba.
func api(t *testing.T, answer reply) (string, *[]call) {
	t.Helper()
	calls := &[]call{}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet && r.URL.Path == "/api/v1/services" {
			io.WriteString(w, `[{"id":"7","name":"order-api"},{"id":"42","name":"customer-api"}]`)
			return
		}
		received := call{path: r.URL.Path}
		if err := json.NewDecoder(r.Body).Decode(&received.body); err != nil {
			t.Error(err)
		}
		*calls = append(*calls, received)
		w.WriteHeader(answer.status)
		io.WriteString(w, answer.body)
	}))
	t.Cleanup(server.Close)
	return server.URL, calls
}

func run(url, stdin string, args ...string) result {
	var stdout, stderr bytes.Buffer
	code := Run(context.Background(), args, Environment{
		Stdin: strings.NewReader(stdin), Stdout: &stdout, Stderr: &stderr, Version: "1.2.3",
		Getenv: func(name string) string { return map[string]string{"CONTRACTGUARD_URL": url}[name] },
	})
	return result{code, stdout.String(), stderr.String()}
}

func file(t *testing.T, content string) string {
	t.Helper()
	path := filepath.Join(t.TempDir(), "openapi.yaml")
	if err := os.WriteFile(path, []byte(content), 0o600); err != nil {
		t.Fatal(err)
	}
	return path
}

func evaluation(decision string) string {
	return `{"decision":"` + decision + `","reasons":["motivo del resultado"],"risk":{"score":77,"level":"CRITICAL"},
		"comparison":` + comparison + `,
		"affectedServices":[{"service":{"name":"billing-service","project":"Facturación","status":"ACTIVE"},
			"kind":"CONFIRMED","path":["customer-api","billing-service"]}],
		"recommendedTests":[{"consumer":"billing-service","method":"GET","path":"/customers/{id}","suite":"billing-contract-tests"},
			{"consumer":"loyalty-app","method":"GET","path":"/customers/{id}","suite":null}]}`
}

func expect(t *testing.T, got result, code int, fragments ...string) {
	t.Helper()
	if got.code != code {
		t.Fatalf("código %d, se esperaba %d\n%s%s", got.code, code, got.stdout, got.stderr)
	}
	text := got.stdout
	if code == ExitError {
		text = got.stderr
		if got.stdout != "" {
			t.Errorf("un error no debe escribir en la salida estándar: %q", got.stdout)
		}
	} else if got.stderr != "" {
		t.Errorf("salida de error inesperada: %q", got.stderr)
	}
	for _, fragment := range fragments {
		if !strings.Contains(text, fragment) {
			t.Errorf("falta %q en:\n%s", fragment, text)
		}
	}
}

func TestDiffShowsBreakingChangesFirstAndFails(t *testing.T) {
	url, calls := api(t, reply{200, comparison})
	got := run(url, "", "diff", file(t, "contrato base"), file(t, "contrato nuevo"))

	expect(t, got, ExitBlocked, "Incompatible", "GET /customers/{id}", "response.email",
		"response.customerId → response.id, y también cambia de tipo")
	if strings.Index(got.stdout, "Incompatible") > strings.Index(got.stdout, "Compatible ") {
		t.Errorf("lo incompatible debe aparecer primero:\n%s", got.stdout)
	}
	sent := (*calls)[0]
	if sent.path != "/api/v1/contracts/comparisons" || sent.body["base"] != "contrato base" || sent.body["head"] != "contrato nuevo" {
		t.Errorf("solicitud inesperada: %+v", sent)
	}
}

func TestDiffWithoutBreakingChangesSucceeds(t *testing.T) {
	for _, severity := range []string{"COMPATIBLE", "WARNING"} {
		url, _ := api(t, reply{200, `{"severity":"` + severity + `","changes":[]}`})
		expect(t, run(url, "", "diff", file(t, "a"), file(t, "b")), ExitOK, "No hay cambios de contrato")
	}
}

func TestReadsOneContractFromStandardInput(t *testing.T) {
	url, calls := api(t, reply{200, comparison})
	expect(t, run(url, "desde la entrada", "diff", "-", file(t, "nuevo")), ExitBlocked)
	if (*calls)[0].body["base"] != "desde la entrada" {
		t.Errorf("solicitud inesperada: %+v", (*calls)[0])
	}
	expect(t, run(url, "x", "diff", "-", "-"), ExitError, "solo un contrato")
}

func TestCheckExitCodeFollowsTheDecision(t *testing.T) {
	for decision, want := range map[string]struct {
		code int
		text string
	}{
		"PASSED":  {ExitOK, "customer-api: APROBADO\n"},
		"WARNING": {ExitOK, "customer-api: APROBADO CON ADVERTENCIAS"},
		"BLOCKED": {ExitBlocked, "customer-api: BLOQUEADO"},
	} {
		t.Run(decision, func(t *testing.T) {
			url, calls := api(t, reply{200, evaluation(decision)})
			// Las opciones se admiten también después del archivo.
			got := run(url, "", "check", file(t, "propuesto"), "--service", "customer-api")
			expect(t, got, want.code, want.text, "77/100 (crítico)", "motivo del resultado", "Facturación",
				"en funcionamiento", "customer-api → billing-service", "billing-contract-tests", "sin suite registrada")
			if sent := (*calls)[0]; sent.path != "/api/v1/services/42/evaluations" || sent.body["content"] != "propuesto" {
				t.Errorf("solicitud inesperada: %+v", sent)
			}
		})
	}
}

func TestCheckRejectsAnUnknownService(t *testing.T) {
	url, calls := api(t, reply{200, evaluation("PASSED")})
	expect(t, run(url, "", "check", "--service", "otro", file(t, "x")), ExitError, `"otro"`)
	if len(*calls) != 0 {
		t.Error("no debía evaluarse nada")
	}
}

func TestNeverSucceedsWhenItCannotCheck(t *testing.T) {
	for name, test := range map[string]struct {
		answer reply
		text   string
	}{
		"contrato inválido":    {reply{422, `{"detail":"El contrato no es válido","errors":["falta info"]}`}, "falta info"},
		"error interno":        {reply{500, `{"detail":"Error interno"}`}, "Error interno"},
		"proxy con HTML":       {reply{502, `<html>`}, "502"},
		"éxito con HTML":       {reply{200, `<html>`}, "inesperada"},
		"respuesta vacía":      {reply{200, ``}, "inesperada"},
		"sin decisión":         {reply{200, `{}`}, "desconocida"},
		"decisión desconocida": {reply{200, `{"decision":"MAYBE"}`}, "MAYBE"},
	} {
		t.Run(name, func(t *testing.T) {
			url, _ := api(t, test.answer)
			for _, extra := range [][]string{nil, {"--json"}} {
				args := append([]string{"check", "--service", "customer-api", file(t, "x")}, extra...)
				expect(t, run(url, "", args...), ExitError, test.text)
			}
		})
	}

	url, _ := api(t, reply{200, `{}`})
	expect(t, run(url, "", "diff", file(t, "a"), file(t, "b")), ExitError, "severidad desconocida")
	url, _ = api(t, reply{422, `{"detail":"Hay contratos no válidos","baseErrors":["mal la base"],"headErrors":["mal el nuevo"]}`})
	expect(t, run(url, "", "diff", file(t, "a"), file(t, "b")), ExitError, "Contrato base", "mal la base", "mal el nuevo")
}

func TestExplainsThatTheAPIIsNotAvailable(t *testing.T) {
	server := httptest.NewServer(http.NotFoundHandler())
	server.Close()
	expect(t, run(server.URL, "", "check", "--service", "customer-api", file(t, "x")), ExitError, "no se pudo consultar la API")
}

func TestJSONOutputIsTheCompleteAnswer(t *testing.T) {
	url, _ := api(t, reply{200, evaluation("BLOCKED")})
	got := run(url, "", "check", "--json", "--service", "customer-api", file(t, "x"))
	expect(t, got, ExitBlocked)
	var want, received any
	if err := json.Unmarshal([]byte(got.stdout), &received); err != nil {
		t.Fatal(err)
	}
	json.Unmarshal([]byte(evaluation("BLOCKED")), &want)
	a, _ := json.Marshal(want)
	b, _ := json.Marshal(received)
	if !bytes.Equal(a, b) {
		t.Errorf("respuesta distinta:\n%s\n%s", a, b)
	}
}

func TestControlCharactersNeverReachTheTerminal(t *testing.T) {
	hostile := `\u001b[2J\u009b\u202e\t\r\n`
	url, _ := api(t, reply{200, strings.NewReplacer("motivo", hostile, "response.email", hostile,
		"Facturación", hostile, "billing-contract-tests", hostile).Replace(evaluation("BLOCKED"))})
	got := run(url, "", "check", "--service", "customer-api", file(t, "x"))
	expect(t, got, ExitBlocked, "[2J")
	failed, _ := api(t, reply{422, `{"detail":"` + hostile + `","errors":["` + hostile + `"]}`})
	got.stdout += run(failed, "", "check", "--service", "customer-api", file(t, "x")).stderr
	if strings.ContainsAny(got.stdout, "\x1b\u009b\u202e\t\r") {
		t.Errorf("hay caracteres de control: %q", got.stdout)
	}
}

func TestRejectsIncorrectUse(t *testing.T) {
	existing := file(t, "x")
	for name, test := range map[string]struct {
		args []string
		text string
	}{
		"sin comando":        {nil, "falta el comando"},
		"comando":            {[]string{"borrar"}, "borrar"},
		"opción":             {[]string{"diff", "--otra", existing, existing}, "otra"},
		"un solo archivo":    {[]string{"diff", existing}, "necesita 2"},
		"sin servicio":       {[]string{"check", existing}, "--service"},
		"archivo que falta":  {[]string{"diff", existing, "no-existe.yaml"}, "no-existe.yaml"},
		"dirección inválida": {[]string{"diff", "--url", "file:///etc", existing, existing}, "URL"},
	} {
		t.Run(name, func(t *testing.T) { expect(t, run("", "", test.args...), ExitError, test.text) })
	}
}

func TestShowsHelpAndVersion(t *testing.T) {
	expect(t, run("", "", "help"), ExitOK, "Código de salida")
	expect(t, run("", "", "check", "--help"), ExitOK, "Código de salida")
	expect(t, run("", "", "version"), ExitOK, "contractguard 1.2.3")
}
