package service

import (
	"errors"
	"github.com/WhiteBr1ck/MyPlayerGO/internal/mpv"
)

type AndroidDiscPlan struct {
	Path     string              `json:"path"`
	Device   string              `json:"device"`
	Playlist string              `json:"playlist"`
	Notice   string              `json:"notice"`
	Titles   []mpv.DiscTitleItem `json:"titles"`
}

// AndroidDiscPlan preserves upstream MPLS/EDL/ISO parsing without requiring a
// desktop mpv process. Native Android decides whether its engine can open bd://.
func (a *AppAPI) AndroidDisc(req mpv.PlayRequest) (AndroidDiscPlan, error) {
	req.ForceDirect = true
	req.BlurayMenu = false
	req.NewWindow = false
	out, done, err := a.resolveDiscPlayable(req)
	if err != nil {
		return AndroidDiscPlan{}, err
	}
	if !done {
		return AndroidDiscPlan{}, errors.New("not a supported Blu-ray disc")
	}
	return AndroidDiscPlan{out.Path, out.DiscDevice, out.DiscPlaylist, out.DiscNotice, out.DiscTitles}, nil
}
