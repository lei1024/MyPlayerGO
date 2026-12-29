//go:build !android

package winx

import (
	"sync/atomic"
	"time"
	"unsafe"

	"golang.org/x/sys/unix"
)

// GLib and WebKitGTK set signal handlers of their own, without SA_ONSTACK.
// Such a handler runs on the stack of whatever the thread is doing, and a
// goroutine's may have 2 KB: the frame the kernel puts there is larger and
// went over the stack of another goroutine. SIGCHLD, which an older GLib
// listens to (2.72, Ubuntu 22.04; not 2.74 and later), comes each time a
// player closes (mpv and the page's process end), and in about one of 60 the
// app ended with it. With the flag they run on the signal stack Go gives each
// of its threads; others go on as before.

// kernelSigaction is struct sigaction as the kernel has it (amd64, arm64).
type kernelSigaction struct {
	handler  uintptr
	flags    uint64
	restorer uintptr
	mask     uint64
}

const saOnStack = 0x08000000

// Not SIGUSR1 and SIGXCPU: with them JavaScriptCore stops its own threads,
// and looks at the stack they are on.
var onStackSignals = []unix.Signal{unix.SIGCHLD, unix.SIGSEGV, unix.SIGBUS, unix.SIGILL, unix.SIGFPE}

func sigaction(s unix.Signal, set, old *kernelSigaction) bool {
	_, _, e := unix.RawSyscall6(unix.SYS_RT_SIGACTION, uintptr(s), uintptr(unsafe.Pointer(set)), uintptr(unsafe.Pointer(old)), unsafe.Sizeof(old.mask), 0, 0)
	return e == 0
}

func signalsOnStack() {
	for _, s := range onStackSignals {
		var a kernelSigaction
		if !sigaction(s, nil, &a) || a.handler <= 1 || a.flags&saOnStack != 0 { // 0 the default, 1 ignored
			continue
		}
		a.flags |= saOnStack
		sigaction(s, &a, nil)
	}
}

var signalsUntil atomic.Int64

// KeepSignalsOnStack is called with each new window: the handlers come with
// the first page's process, a moment later.
func KeepSignalsOnStack() {
	const long = 5 * time.Second
	if signalsUntil.Swap(time.Now().Add(long).UnixNano()) != 0 {
		return // the goroutine below goes on longer
	}
	go func() {
		for {
			signalsOnStack()
			time.Sleep(25 * time.Millisecond)
			if u := signalsUntil.Load(); time.Now().UnixNano() > u && signalsUntil.CompareAndSwap(u, 0) {
				signalsOnStack()
				return
			}
		}
	}()
}
