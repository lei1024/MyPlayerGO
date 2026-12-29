//go:build !windows && !darwin && !linux || android

package service

func systemSubtitleFonts(bool) []SubtitleFont { return nil }
