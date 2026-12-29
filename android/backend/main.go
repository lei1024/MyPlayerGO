// Android entrypoint for the upstream Go service and VFS. Java calls this
// shared library through JNI, with UTF-8 JSON byte arrays as on iOS.
package main

/*
#include <stdlib.h>
*/
import "C"

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"path"
	"strings"
	"sync"
	"time"
	"unsafe"
)

type event struct {
	Name string          `json:"name"`
	Data json.RawMessage `json:"data"`
}

var eventMu sync.Mutex
var events []event
var startMu sync.Mutex

// Services emit through the same mobile-host events used by the iOS app.
func send(_ int64, kind int32, name string, data []byte) {
	if kind != 2 {
		return
	}
	eventMu.Lock()
	defer eventMu.Unlock()
	// Bound unconsumed UI state events; never discard a playback command in
	// ordinary operation. Coalesce redundant state/status updates.
	critical := name == "mpg:load" || name == "mpg:command" || name == "mpg:stopped"
	if !critical && len(events) > 100 {
		for i := len(events) - 1; i >= 0; i-- {
			if events[i].Name == name {
				events[i] = event{name, append([]byte(nil), data...)}
				return
			}
		}
	}
	if len(events) >= 2048 {
		for i, e := range events {
			if !strings.HasPrefix(e.Name, "mpg:") {
				events = append(events[:i], events[i+1:]...)
				break
			}
		}
		if len(events) >= 4096 {
			return
		}
	}
	if !json.Valid(data) {
		data = []byte("null")
	}
	events = append(events, event{name, append([]byte(nil), data...)})
}
func answer(data json.RawMessage, err error) *C.char {
	if err != nil {
		b, _ := json.Marshal(map[string]any{"ok": false, "error": err.Error()})
		return C.CString(string(b))
	}
	if !json.Valid(data) {
		data = []byte("null")
	}
	b, _ := json.Marshal(struct {
		OK   bool            `json:"ok"`
		Data json.RawMessage `json:"data"`
	}{true, data})
	return C.CString(string(b))
}

//export MPGAndroidStart
func MPGAndroidStart(config *C.char) *C.char {
	startMu.Lock()
	defer startMu.Unlock()
	var c startConfig
	if err := json.Unmarshal([]byte(C.GoString(config)), &c); err != nil {
		return answer(nil, err)
	}
	if err := start(c); err != nil {
		return answer(nil, err)
	}
	if err := startStreamGateway(); err != nil {
		return answer(nil, err)
	}
	return answer([]byte("true"), nil)
}

//export MPGAndroidCall
func MPGAndroidCall(method, args *C.char) *C.char {
	if api == nil {
		return answer(nil, errors.New("backend not started"))
	}
	out, err := call(C.GoString(method), []byte(C.GoString(args)))
	return answer(out, err)
}

//export MPGAndroidDrain
func MPGAndroidDrain() *C.char {
	eventMu.Lock()
	batch := events
	events = nil
	eventMu.Unlock()
	if batch == nil {
		batch = []event{}
	}
	b, err := json.Marshal(batch)
	return answer(b, err)
}

//export MPGAndroidFree
func MPGAndroidFree(p unsafe.Pointer) { C.free(p) }

type streamTicket struct {
	server, file string
	created      time.Time
}

var streamMu sync.Mutex
var streamBase string
var tickets = map[string]streamTicket{}

func startStreamGateway() error {
	streamMu.Lock()
	defer streamMu.Unlock()
	if streamBase != "" {
		return nil
	}
	l, e := net.Listen("tcp4", "127.0.0.1:0")
	if e != nil {
		return e
	}
	streamBase = "http://" + l.Addr().String()
	mux := http.NewServeMux()
	mux.HandleFunc("/android-media/", serveAndroidStream)
	srv := &http.Server{Handler: mux, ReadHeaderTimeout: 10 * time.Second, IdleTimeout: 2 * time.Minute}
	go srv.Serve(l)
	return nil
}
func androidStream(server, file string) (string, error) {
	if api == nil || file == "" {
		return "", errors.New("invalid stream")
	}
	if e := startStreamGateway(); e != nil {
		return "", e
	}
	var bytes [24]byte
	if _, e := rand.Read(bytes[:]); e != nil {
		return "", e
	}
	token := hex.EncodeToString(bytes[:])
	streamMu.Lock()
	defer streamMu.Unlock()
	now := time.Now()
	for k, v := range tickets {
		if now.Sub(v.created) > 24*time.Hour {
			delete(tickets, k)
		}
	}
	if len(tickets) > 512 {
		return "", errors.New("too many open playback tickets")
	}
	tickets[token] = streamTicket{server, file, now}
	return streamBase + "/android-media/" + token + "/" + url.PathEscape(path.Base(strings.ReplaceAll(file, "\\", "/"))), nil
}
func serveAndroidStream(w http.ResponseWriter, r *http.Request) {
	if r.Method != "GET" && r.Method != "HEAD" {
		http.Error(w, "method", 405)
		return
	}
	rest := strings.TrimPrefix(r.URL.Path, "/android-media/")
	token, _, _ := strings.Cut(rest, "/")
	streamMu.Lock()
	t, ok := tickets[token]
	streamMu.Unlock()
	if !ok {
		http.NotFound(w, r)
		return
	}
	f, e := api.HostOpen(t.server, t.file)
	if e != nil {
		http.Error(w, fmt.Sprintf("source unavailable"), 502)
		return
	}
	defer f.Close()
	done := make(chan struct{})
	defer close(done)
	go func() {
		select {
		case <-r.Context().Done():
			f.Cancel()
		case <-done:
		}
	}()
	w.Header().Set("Content-Type", "application/octet-stream")
	http.ServeContent(w, r, path.Base(t.file), time.Time{}, io.NewSectionReader(f, 0, f.Size()))
}
func main() {}
