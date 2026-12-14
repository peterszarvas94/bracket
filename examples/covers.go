// Package examples shares the bundled reader's illustrations with Book club.
package examples

import (
	_ "embed"
	"encoding/base64"
)

//go:embed offline/covers/kindred.png
var kindred []byte

//go:embed offline/covers/solaris.png
var solaris []byte

var (
	KindredCover = "data:image/png;base64," + base64.StdEncoding.EncodeToString(kindred)
	SolarisCover = "data:image/png;base64," + base64.StdEncoding.EncodeToString(solaris)
)
