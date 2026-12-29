package service

import (
	"github.com/WhiteBr1ck/MyPlayerGO/internal/winx"
	"golang.org/x/sys/unix"
	"math"
)

func freeBytes(dir string) (int64, bool) {
	var st unix.Statfs_t
	if err := unix.Statfs(dir, &st); err != nil {
		return 0, false
	}
	a, b := uint64(st.Bavail), uint64(st.Bsize)
	if b == 0 {
		return 0, false
	}
	if a > uint64(math.MaxInt64)/b {
		return math.MaxInt64, true
	}
	return int64(a * b), true
}
func appsUseLightTheme() bool { return winx.SystemLightTheme() }
