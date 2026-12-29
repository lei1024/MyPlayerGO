//go:build !android

package mpv

import (
	"os"
	"unsafe"

	"golang.org/x/sys/unix"
)

// exitCode is what a child ended with (a signal's number when one ended it),
// and whether it has. It stays to be waited for.
func exitCode(p *os.Process) (uint32, bool) {
	var si unix.Siginfo
	if err := unix.Waitid(unix.P_PID, p.Pid, &si, unix.WEXITED|unix.WNOHANG|unix.WNOWAIT, nil); err != nil || si.Signo == 0 {
		return 0, false
	}
	// x/sys doesn't name the fields of a child's siginfo: si_pid, si_uid and
	// si_status are 32 bits each, from byte 16 on (amd64 and arm64).
	return uint32(*(*int32)(unsafe.Add(unsafe.Pointer(&si), 24))), true
}
