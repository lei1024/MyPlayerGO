//go:build android

package service

import (
	"context"
	"errors"
	"fmt"
	"slices"
	"strings"
	"time"

	"github.com/WhiteBr1ck/MyPlayerGO/internal/drives"
	"github.com/WhiteBr1ck/MyPlayerGO/internal/store"
)

// AndroidDriveForm reuses the original Go form and provider authorization
// strategy. Mobile UI doesn't maintain a separate list of login URLs,
// cookie names or flows as desktop drivers evolve.
type AndroidDriveForm struct {
	DriveForm
	Flow       drives.Flow `json:"flow"`
	LoginURL   string      `json:"loginUrl,omitempty"`
	CookieURL  string      `json:"cookieUrl,omitempty"`
	CookieName string      `json:"cookieName,omitempty"`
}

// AndroidDriveForms extends the desktop's dynamic catalogue with the known
// provider credential forms and a WebDAV gateway (for cloud drives offering one).
func (a *AppAPI) AndroidDriveForms() ([]AndroidDriveForm, error) {
	if err := a.drivesReady(); err != nil {
		return nil, err
	}
	all, err := a.driveFields()
	if err != nil {
		return nil, err
	}
	forms := []AndroidDriveForm{}
	for driver, fields := range all {
		kind := ""
		var defaults map[string]any
		var provider drives.Kind
		for _, k := range drives.Kinds {
			if k.Driver == driver {
				kind, defaults, provider = k.ID, k.Addition, k
				break
			}
		}
		if driver == "WebDav" {
			kind = "webdav"
		}
		if kind == "" && drives.Offered(driver) {
			kind = drives.Slug(driver)
		}
		if kind == "" {
			continue
		}
		for i := range fields {
			if v, ok := defaults[fields[i].Name]; ok {
				fields[i].Default = fmt.Sprint(v)
			}
		}
		f := driveFormOf(kind, driver, fields)
		flow := provider.Flow
		if flow == "" {
			flow = drives.FlowForm
		}
		forms = append(forms, AndroidDriveForm{DriveForm: f, Flow: flow, LoginURL: provider.LoginURL, CookieURL: provider.CookieURL, CookieName: provider.Cookie})
	}
	slices.SortFunc(forms, func(x, y AndroidDriveForm) int { return strings.Compare(x.Kind, y.Kind) })
	return forms, nil
}

func (a *AppAPI) AndroidDriveStatus() map[string]bool {
	return map[string]bool{
		"installed": drives.ProgramValid(drives.ProgramDir(a.store.DataDir)),
		"enabled":   DrivesOn(a.store),
	}
}

func (a *AppAPI) AndroidDriveEnabled(enabled bool) error {
	exts := a.store.Snapshot().Extensions
	for i := range exts {
		if exts[i].ID == extDrives {
			exts[i].Enabled = enabled
			return a.SaveExtensions(exts)
		}
	}
	ext := store.CloudDrivesExtension()
	ext.Enabled = enabled
	return a.SaveExtensions(append(exts, ext))
}

// AndroidDriveSignInForm connects credentials explicitly supplied by the user.
// Unlike the desktop WebView, Android does not assume a desktop browser
// window is available. Native QR flows are still handled by DriveSignInStart.
func (a *AppAPI) AndroidDriveSignInForm(kind, serverID, name string, values map[string]string) (store.MountServer, error) {
	host, err := a.driveHost(kind, serverID)
	if err != nil {
		return store.MountServer{}, err
	}
	all, err := a.driveFields()
	if err != nil {
		return store.MountServer{}, err
	}
	driver := ""
	base := map[string]any{}
	if k, ok := drives.KindByID(kind); ok {
		driver, base = k.Driver, k.Addition
	} else if kind == "webdav" {
		driver = "WebDav"
	} else {
		for d := range all {
			if drives.Offered(d) && drives.Slug(d) == kind {
				driver = d
				break
			}
		}
	}
	fields, exists := all[driver]
	if driver == "" || !exists {
		return store.MountServer{}, errors.New("OpenList 未提供该网盘驱动")
	}
	add := merged(nil, base)
	// Known fields only: this does not act as an arbitrary admin API.
	for _, f := range fields {
		v, provided := values[f.Name]
		if !provided || v == "" {
			if d, ok := base[f.Name]; ok {
				v = fmt.Sprint(d)
			} else {
				v = f.Default
			}
		}
		if f.Type == "select" && v == "" {
			v, _, _ = strings.Cut(f.Options, ",")
		}
		if x, ok := fieldValue(f, v); ok {
			add[f.Name] = x
		}
	}
	// Some drivers have mutually exclusive authorisation parameters; OpenList
	// validates the actual supplied credential and must report success first.
	required := map[string]string{"quark": "cookie", "uc": "cookie", "aliyun": "refresh_token", "baidu": "refresh_token"}
	if key := required[kind]; key != "" && strings.TrimSpace(values[key]) == "" {
		return store.MountServer{}, fmt.Errorf("请填写 %s 授权凭据", key)
	}
	m := drives.Default.Load()
	if m == nil {
		return store.MountServer{}, drives.ErrNoProgram
	}
	ctx, cancel := context.WithTimeout(context.Background(), 90*time.Second)
	defer cancel()
	if err := m.SignIn(ctx, host, driver, add); err != nil {
		msg := driveErrorText(err)
		for key, value := range values {
			if value != "" && secretDriveField(key) {
				msg = strings.ReplaceAll(msg, value, "••••")
			}
		}
		return store.MountServer{}, errors.New(msg)
	}
	if name = strings.TrimSpace(name); name == "" {
		name = driver
	}
	srv, err := a.saveDrive(host, kind, name, serverID)
	if err != nil {
		// New mount did not make it into the app's state; don't leave it.
		if serverID == "" {
			_ = m.Remove(context.WithoutCancel(ctx), host)
		}
		msg := driveErrorText(err)
		for key, value := range values {
			if secretDriveField(key) && value != "" {
				msg = strings.ReplaceAll(msg, value, "••••")
			}
		}
		return store.MountServer{}, errors.New(msg)
	}
	go func() { _, _ = a.ListDirectory(srv.ID, "/") }()
	return srv, nil
}

func secretDriveField(key string) bool {
	k := strings.ToLower(key)
	for _, word := range []string{"password", "cookie", "token", "secret", "key", "authorization", "passwd"} {
		if strings.Contains(k, word) {
			return true
		}
	}
	return false
}
