//go:build ios || android

package speech

// RunWorker: iOS starts no processes.
func RunWorker([]string) int { return 1 }
