// dcc is a thin MCP client for the DCC platform.
package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"strconv"
	"fmt"
	"io"
	"net/http"
	"os"
	"strings"
)

type client struct {
	endpoint string
	session  string
	http     *http.Client
	nextID   int
}

func newClient(endpoint string) *client {
	return &client{endpoint: endpoint, http: &http.Client{}}
}

func (c *client) post(payload map[string]any) (string, error) {
	body, err := json.Marshal(payload)
	if err != nil {
		return "", err
	}
	req, err := http.NewRequest(http.MethodPost, c.endpoint, bytes.NewReader(body))
	if err != nil {
		return "", err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json, text/event-stream")
	if c.session != "" {
		req.Header.Set("Mcp-Session-Id", c.session)
	}
	resp, err := c.http.Do(req)
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	if sid := resp.Header.Get("Mcp-Session-Id"); sid != "" {
		c.session = sid
	}
	raw, err := io.ReadAll(resp.Body)
	if err != nil {
		return "", err
	}
	return string(raw), nil
}

func (c *client) initialize() error {
	c.nextID++
	payload := map[string]any{
		"jsonrpc": "2.0", "id": c.nextID, "method": "initialize",
		"params": map[string]any{
			"protocolVersion": "2025-06-18",
			"capabilities":    map[string]any{},
			"clientInfo":      map[string]any{"name": "dcc-cli", "version": "0.1.0"},
		},
	}
	if _, err := c.post(payload); err != nil {
		return err
	}
	_, err := c.post(map[string]any{"jsonrpc": "2.0", "method": "notifications/initialized"})
	return err
}

func (c *client) call(tool string, args map[string]any) (string, error) {
	c.nextID++
	payload := map[string]any{
		"jsonrpc": "2.0", "id": c.nextID, "method": "tools/call",
		"params": map[string]any{"name": tool, "arguments": args},
	}
	raw, err := c.post(payload)
	if err != nil {
		return "", err
	}
	scanner := bufio.NewScanner(strings.NewReader(raw))
	scanner.Buffer(make([]byte, 1<<20), 1<<20)
	for scanner.Scan() {
		line := scanner.Text()
		if !strings.HasPrefix(line, "data: ") {
			continue
		}
		var envelope struct {
			Result struct {
				Content []struct {
					Text string `json:"text"`
				} `json:"content"`
				IsError bool `json:"isError"`
			} `json:"result"`
			Error *struct {
				Message string `json:"message"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(strings.TrimPrefix(line, "data: ")), &envelope); err != nil {
			return "", err
		}
		if envelope.Error != nil {
			return "", fmt.Errorf("%s", envelope.Error.Message)
		}
		if len(envelope.Result.Content) > 0 {
			return envelope.Result.Content[0].Text, nil
		}
	}
	return "", fmt.Errorf("no response payload from MCP server")
}

func usage() {
	fmt.Fprint(os.Stderr, `dcc — MCP client for DCC

Usage:
  dcc search <query> [--kind CONCEPT|DICTIONARY|ENTITY] [--limit 10]
  dcc describe <KIND> <code> [--version 1.0.0]
  dcc apply <kind> <json> --message "feat: ..." [--mode CREATE|EXTEND]
  dcc map <json>
  dcc generate <entity> <version> <app> <kind> <target> <format>
  dcc impact <kind> <code> <change>
  dcc call <tool> <json>

Global flags: --endpoint (default http://localhost:8080/mcp)
`)
}

func main() {
	if len(os.Args) < 2 {
		usage()
		os.Exit(2)
	}
	cmd := os.Args[1]
	endpoint := os.Getenv("DCC_MCP_ENDPOINT")
	if endpoint == "" {
		endpoint = "http://localhost:8080/mcp"
	}
	kind := ""
	limit := 10
	version := ""
	message := ""
	mode := "CREATE"
	var args []string
	rest := os.Args[2:]
	for i := 0; i < len(rest); i++ {
		switch rest[i] {
		case "--endpoint":
			i++
			endpoint = rest[i]
		case "--kind":
			i++
			kind = rest[i]
		case "--limit":
			i++
			limit, _ = strconv.Atoi(rest[i])
		case "--version":
			i++
			version = rest[i]
		case "--message":
			i++
			message = rest[i]
		case "--mode":
			i++
			mode = rest[i]
		default:
			args = append(args, rest[i])
		}
	}

	c := newClient(endpoint)
	if err := c.initialize(); err != nil {
		fmt.Fprintln(os.Stderr, "initialize:", err)
		os.Exit(1)
	}

	var tool string
	payload := map[string]any{}
	switch cmd {
	case "search":
		tool = "search"
		payload["query"] = strings.Join(args, " ")
		payload["limit"] = limit
		if kind != "" {
			payload["kinds"] = []string{kind}
		}
	case "describe":
		tool = "describe"
		if len(args) < 2 {
			usage()
			os.Exit(2)
		}
		payload["kind"] = args[0]
		payload["code"] = args[1]
		if version != "" {
			payload["version"] = version
		}
	case "apply":
		tool = "apply"
		if len(args) < 2 {
			usage()
			os.Exit(2)
		}
		var body map[string]any
		if err := json.Unmarshal([]byte(args[1]), &body); err != nil {
			fmt.Fprintln(os.Stderr, "payload:", err)
			os.Exit(2)
		}
		payload["kind"] = strings.ToUpper(args[0])
		payload["payload"] = body
		payload["mode"] = mode
		payload["message"] = message
	case "map":
		tool = "map"
		if len(args) < 1 {
			usage()
			os.Exit(2)
		}
		if err := json.Unmarshal([]byte(args[0]), &payload); err != nil {
			fmt.Fprintln(os.Stderr, "payload:", err)
			os.Exit(2)
		}
	case "generate":
		tool = "generate"
		if len(args) < 6 {
			usage()
			os.Exit(2)
		}
		payload["entityCode"] = args[0]
		payload["entityVersion"] = args[1]
		payload["applicationCode"] = args[2]
		payload["targetKind"] = args[3]
		payload["targetName"] = args[4]
		payload["format"] = args[5]
	case "impact":
		tool = "impact"
		if len(args) < 3 {
			usage()
			os.Exit(2)
		}
		payload["kind"] = strings.ToUpper(args[0])
		payload["code"] = args[1]
		payload["change"] = args[2]
	case "call":
		if len(args) < 2 {
			usage()
			os.Exit(2)
		}
		tool = args[0]
		if err := json.Unmarshal([]byte(args[1]), &payload); err != nil {
			fmt.Fprintln(os.Stderr, "payload:", err)
			os.Exit(2)
		}
	default:
		usage()
		os.Exit(2)
	}

	out, err := c.call(tool, payload)
	if err != nil {
		fmt.Fprintln(os.Stderr, "error:", err)
		os.Exit(1)
	}
	var pretty bytes.Buffer
	if json.Indent(&pretty, []byte(out), "", "  ") == nil {
		fmt.Println(pretty.String())
	} else {
		fmt.Println(out)
	}
}
