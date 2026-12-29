package cli

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"time"
)

const maxResponseBytes = 64 << 20

// Client usa las operaciones de la API que no guardan nada ni exigen clave.
type Client struct {
	base string
	http *http.Client
}

// Problem es un error de la API en formato RFC 9457.
type Problem struct {
	Status     int      `json:"-"`
	Detail     string   `json:"detail"`
	Errors     []string `json:"errors"`
	BaseErrors []string `json:"baseErrors"`
	HeadErrors []string `json:"headErrors"`
}

func (p *Problem) Error() string {
	if p.Detail == "" {
		return fmt.Sprintf("la API respondió %d", p.Status)
	}
	return fmt.Sprintf("%s (la API respondió %d)", p.Detail, p.Status)
}

func NewClient(address string) (*Client, error) {
	parsed, err := url.Parse(address)
	if err != nil || (parsed.Scheme != "http" && parsed.Scheme != "https") || parsed.Host == "" {
		return nil, errors.New("la dirección de la API debe ser una URL http o https")
	}
	return &Client{base: strings.TrimRight(address, "/") + "/api/v1", http: &http.Client{Timeout: time.Minute}}, nil
}

func (c *Client) Compare(ctx context.Context, base, head string) (json.RawMessage, error) {
	return c.send(ctx, http.MethodPost, "/contracts/comparisons", map[string]string{"base": base, "head": head})
}

func (c *Client) Evaluate(ctx context.Context, serviceID, contract string) (json.RawMessage, error) {
	return c.send(ctx, http.MethodPost, "/services/"+url.PathEscape(serviceID)+"/evaluations",
		map[string]string{"content": contract})
}

// ServiceID busca un servicio por su nombre, que es único sin distinguir mayúsculas.
func (c *Client) ServiceID(ctx context.Context, name string) (string, error) {
	raw, err := c.send(ctx, http.MethodGet, "/services", nil)
	if err != nil {
		return "", err
	}
	var services []struct{ ID, Name string }
	if err := decode(raw, &services); err != nil {
		return "", err
	}
	for _, service := range services {
		if service.ID != "" && strings.EqualFold(service.Name, name) {
			return service.ID, nil
		}
	}
	return "", fmt.Errorf("no hay ningún servicio registrado con el nombre %q", name)
}

func (c *Client) send(ctx context.Context, method, path string, body any) (json.RawMessage, error) {
	var payload io.Reader
	if body != nil {
		encoded, err := json.Marshal(body)
		if err != nil {
			return nil, err
		}
		payload = bytes.NewReader(encoded)
	}
	request, err := http.NewRequestWithContext(ctx, method, c.base+path, payload)
	if err != nil {
		return nil, err
	}
	request.Header.Set("Accept", "application/json")
	if body != nil {
		request.Header.Set("Content-Type", "application/json")
	}
	response, err := c.http.Do(request)
	if err != nil {
		return nil, fmt.Errorf("no se pudo consultar la API: %w", err)
	}
	defer response.Body.Close()
	content, err := io.ReadAll(io.LimitReader(response.Body, maxResponseBytes))
	if err != nil {
		return nil, fmt.Errorf("la respuesta de la API se interrumpió: %w", err)
	}
	if response.StatusCode != http.StatusOK {
		problem := &Problem{}
		// Un proxy puede responder con HTML: en ese caso basta con el código.
		_ = json.Unmarshal(content, problem)
		problem.Status = response.StatusCode
		return nil, problem
	}
	return content, nil
}
