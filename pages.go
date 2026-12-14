package main

import "hypermedia-demo/ui"

// Other destinations are small read-only previews in this one-page mockup.
var pages = []ui.Page{
	{ID: "dashboard", Label: "Dashboard", Icon: "dashboard", Dock: true, Rows: []ui.Item{
		{Title: "Next show", Value: "A38 Ship"}, {Title: "Date", Value: "19 Dec 2026"}, {Title: "Members", Value: "4"},
	}},
	{ID: "events", Label: "Events", Icon: "calendar", Dock: true, Rows: []ui.Item{
		{Title: "A38 Ship", Value: "19 Dec 2026"}, {Title: "Akvárium Klub", Value: "12 Dec 2026"}, {Title: "Pécs", Value: "2 Dec 2026"},
	}},
	{ID: "settle", Label: "Settle up", Icon: "wallet", Dock: true, Rows: []ui.Item{
		{Title: "Akvárium Klub", Value: "240 000 Ft"}, {Title: "Members", Value: "4"}, {Title: "Per member", Value: "60 000 Ft"},
	}},
	{ID: "payouts", Label: "My payouts", Icon: "payouts", Dock: true, Rows: []ui.Item{
		{Title: "Akvárium Klub", Value: "60 000 Ft"}, {Title: "Pécs", Value: "45 000 Ft"},
	}},
	{ID: "members", Label: "Members", Icon: "members", Dock: true, Rows: []ui.Item{
		{Title: "Nora Kiss", Value: "Vocals"}, {Title: "Dani Nagy", Value: "Guitar"}, {Title: "Eva Toth", Value: "Bass"}, {Title: "Peter Kovacs", Value: "Drums"},
	}},
	{ID: "home", Label: "Expenses", Icon: "coins"},
	{ID: "wallets", Label: "Wallets", Icon: "wallet", Rows: []ui.Item{
		{Title: wallets[0], Value: "Bank"}, {Title: wallets[1], Value: "Cash"}, {Title: wallets[2], Value: "Card"},
	}},
	{ID: "band", Label: "Band", Icon: "music", Rows: []ui.Item{
		{Title: "Silver Pines", Value: "Budapest"}, {Title: "Currency", Value: "HUF"},
	}},
}
