//go:build !windows && !linux || android

package mpv

import "os"

// exitCode isn't known here: a player that ends at once is noticed late.
func exitCode(*os.Process) (uint32, bool) { return 0, false }
