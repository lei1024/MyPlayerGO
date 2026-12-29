//go:build !linux || android

package winx

// KeepSignalsOnStack is for Linux only.
func KeepSignalsOnStack() {}
