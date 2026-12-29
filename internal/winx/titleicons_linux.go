//go:build linux && !android

package winx

import (
	"sync"

	"github.com/ebitengine/purego"
)

// The icons of the title buttons are drawn here, over what the GtkImages in
// them hold: that comes from the desktop's icon theme, and may be a coloured
// picture. Their colour is the button's (TitleButtonsCSS).

// titleIcons are the shapes by the names GTK's header bar asks the icon theme
// for: outlines, x and y in turn, in a square of 16. One inside another is a
// hole.
var titleIcons = map[string][][]float64{
	"window-minimize-symbolic": {{4, 10, 12, 10, 12, 12, 4, 12}},
	"window-maximize-symbolic": {{4, 4, 12, 4, 12, 12, 4, 12}, {6, 6, 10, 6, 10, 10, 6, 10}},
	"window-restore-symbolic":  {{5, 5, 11, 5, 11, 11, 5, 11}, {7, 7, 9, 7, 9, 9, 7, 9}},
	"window-close-symbolic": {{4, 4, 5.4, 4, 8, 6.6, 10.6, 4, 12, 4, 12, 5.4, 9.4, 8, 12, 10.6,
		12, 12, 10.6, 12, 8, 9.4, 5.4, 12, 4, 12, 4, 10.6, 6.6, 8, 4, 5.4}},
}

var iconCalls struct {
	once                     sync.Once
	err                      error
	forall                   func(container, fn, data uintptr)
	containerType, imageType func() uintptr
	name                     func(image uintptr, name *uintptr, size *int32)
	stateOf                  func(style uintptr) uint32
	colorOf                  func(style uintptr, state uint32, rgba *[4]float64)
	data                     func(object uintptr, key string) uintptr
	setData                  func(object uintptr, key string, value uintptr)
	moveTo, lineTo           func(cr uintptr, x, y float64)
	source                   func(cr uintptr, r, g, b, a float64)
	fillRule                 func(cr uintptr, rule int32)
	onChild, onDraw          uintptr
}

func loadIcons() error {
	if err := loadRound(); err != nil {
		return err
	}
	g := &iconCalls
	g.once.Do(func() {
		for lib, fns := range map[string]map[string]any{
			"libgtk-3.so.0": {
				"gtk_container_forall": &g.forall, "gtk_container_get_type": &g.containerType, "gtk_image_get_type": &g.imageType,
				"gtk_image_get_icon_name": &g.name, "gtk_style_context_get_state": &g.stateOf, "gtk_style_context_get_color": &g.colorOf,
				"g_object_get_data": &g.data, "g_object_set_data": &g.setData,
			},
			"libcairo.so.2": {"cairo_move_to": &g.moveTo, "cairo_line_to": &g.lineTo, "cairo_set_source_rgba": &g.source, "cairo_set_fill_rule": &g.fillRule},
		} {
			h, err := purego.Dlopen(lib, purego.RTLD_NOW|purego.RTLD_GLOBAL)
			if err != nil {
				g.err = err
				return
			}
			for name, fn := range fns {
				p, err := purego.Dlsym(h, name)
				if err != nil {
					g.err = err
					return
				}
				purego.RegisterFunc(fn, p)
			}
		}
		g.onChild = purego.NewCallback(func(widget, _ uintptr) uintptr { drawIcons(widget); return 0 })
		g.onDraw = purego.NewCallback(func(image, cr, _ uintptr) uintptr { return drawIcon(image, cr) })
	})
	return g.err
}

// drawIcons has the images in a header bar drawn by drawIcon. UI thread.
func drawIcons(widget uintptr) {
	if loadIcons() != nil {
		return
	}
	g := &iconCalls
	switch {
	case gdkCalls.isA(widget, g.imageType()):
		const key = "mpg-icon"
		if g.data(widget, key) == 0 {
			g.setData(widget, key, 1)
			gdkCalls.connect(widget, "draw", g.onDraw, 0, 0, 0)
		}
	case gdkCalls.isA(widget, g.containerType()):
		g.forall(widget, g.onChild, 0) // the bar's own boxes too
	}
}

// drawIcon draws a title button's icon. A true return says it is done.
func drawIcon(image, cr uintptr) uintptr {
	g, c := &iconCalls, &roundCalls
	var name uintptr
	g.name(image, &name, nil)
	icon := titleIcons[cString(name)]
	if icon == nil {
		return 0
	}
	var at [4]int32
	var rgba [4]float64
	c.alloc(image, &at)
	style := gdkCalls.style(image)
	g.colorOf(style, g.stateOf(style), &rgba)
	x, y := float64((at[2]-16)/2), float64((at[3]-16)/2)
	c.newPath(cr)
	for _, outline := range icon {
		g.moveTo(cr, x+outline[0], y+outline[1])
		for i := 2; i < len(outline); i += 2 {
			g.lineTo(cr, x+outline[i], y+outline[i+1])
		}
		c.closePath(cr)
	}
	g.fillRule(cr, 1) // CAIRO_FILL_RULE_EVEN_ODD
	g.source(cr, rgba[0], rgba[1], rgba[2], rgba[3])
	c.fill(cr)
	return 1
}
