// Package ui describes the same presentation for HTML and HXML.
package ui

import "github.com/peterszarvas94/bracket/brackethttp"

type Screen struct {
	Title, Band, Stream string
	Current             Page
	Balances            []Item
	Cards               []List
	Pages               []Page
	Filters, Sort       []Link
	Summary             List
	Form                Form
	List                List
}

func (p Page) Path() string {
	if p.ID == "dashboard" {
		return "/"
	}
	return "/" + p.ID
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
	ID, Error, Invalid string
	Saved              bool
	Fields             []Field
	Submit             Action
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
	ID, Label, Empty, Href string
	Items                  []Item
}

type Item struct {
	Href                              string
	Percent                           int
	ID, Title, Detail, Value, Status  string
	Ref, Date, PaidAt, Tone, Progress string
	Actions                           []Action
}

func (s Screen) Views() brackethttp.Views { return brackethttp.Views{HTML: Web(s), HXML: Native(s)} }
func (f Form) Views() brackethttp.Views {
	return brackethttp.Views{HTML: WebForm(f), HXML: NativeForm(f)}
}
func (l List) Views() brackethttp.Views {
	return brackethttp.Views{HTML: WebList(l), HXML: NativeList(l)}
}
