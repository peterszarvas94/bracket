// Package ui describes the same presentation for HTML and HXML.
package ui

import (
	"bytes"
	_ "embed"
	"html/template"
)

type Screen struct {
	Title, Band, Stream string
	Pages               []Page
	Filters, Sort       []Link
	Summary             List
	Form                Form
	List                List
}

type Link struct {
	Label, Href string
	Selected    bool
}

type Page struct {
	ID, Label, Icon string
	Dock            bool
	Rows            []Item
}

type Form struct {
	ID, Error string
	Saved     bool
	Fields    []Field
	Submit    Action
}

type Field struct {
	Name, Label, Value string
	Numeric            bool
	Options            []string
}

// Both renderers support POST actions. The enclosing form or item is the target.
type Action struct {
	Label, Href string
	Confirm     *Alert
}

type Alert struct{ Title, Message, Cancel string }

type List struct {
	ID, Label, Empty string
	Items            []Item
}

type Item struct {
	ID, Title, Detail, Value, Status  string
	Ref, Date, PaidAt, Tone, Progress string
	Actions                           []Action
}

//go:embed web.html
var web string

//go:embed native.hxml
var native string

var HTML = template.Must(template.New("html").Parse(web))
var HXML = template.Must(template.New("hxml").Parse(native))

func Render(t *template.Template, part string, data any) (string, error) {
	var b bytes.Buffer
	err := t.ExecuteTemplate(&b, part, data)
	return b.String(), err
}
