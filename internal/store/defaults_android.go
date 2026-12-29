package store

func defaultFallbackFont() string { return "Noto Sans CJK SC" }
func defaultHwdecMode() string    { return "auto-safe" }
func normalizeFallbackFont(f string) string {
	if f == "" {
		return defaultFallbackFont()
	}
	return f
}
func normalizeHwdecMode(m string) string {
	switch m {
	case "", "d3d11va", "videotoolbox":
		return defaultHwdecMode()
	}
	return m
}
