// Comando contractguard: comprueba cambios de contratos OpenAPI con la API de ContractGuard.
package main

import (
	"context"
	"os"
	"os/signal"

	"github.com/loricode/ContractGuardEnterprise/cli/internal/cli"
)

var version = "desarrollo"

func main() {
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt)
	defer stop()
	os.Exit(cli.Run(ctx, os.Args[1:], cli.Environment{
		Stdin: os.Stdin, Stdout: os.Stdout, Stderr: os.Stderr, Getenv: os.Getenv, Version: version,
	}))
}
