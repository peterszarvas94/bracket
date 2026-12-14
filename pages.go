package main

import (
	"fmt"

	"github.com/peterszarvas94/bracket/ui"
)

var upcoming = []ui.Item{
	{Title: "Winter sessions", Detail: "19 Dec · A38 Ship", Status: "Confirmed", Value: money(320000)},
	{Title: "New Year’s Eve", Detail: "31 Dec · Budapest Park", Status: "Confirmed", Value: money(480000)},
}

var unpaidEvents = []ui.Item{
	{Title: "Akvárium Klub", Detail: "12 Dec · Unpaid", Value: money(240000)},
}

var offers = []ui.Item{
	{Title: "Spring opening", Detail: "Dürer Kert · 13 Mar", Value: money(380000)},
	{Title: "Summer festival", Detail: "Lake Sounds · 17 Jul", Value: money(520000)},
}

var clients = []ui.Item{
	{Title: "Budapest Park", Value: money(1200000)},
	{Title: "A38 Ship", Value: money(960000)},
	{Title: "Akvárium Klub", Value: money(720000)},
}

// The first five destinations are Bandcash's mobile dock, in display order.
var pages = []ui.Page{
	{ID: "dashboard", Label: "Dashboard", Icon: "dashboard", Dock: true},
	{ID: "events", Label: "Events", Icon: "calendar", Dock: true, Rows: append(append(upcoming, unpaidEvents...),
		ui.Item{Title: "Pécs", Detail: "2 Dec · Paid", Value: money(180000)})},
	{ID: "settle", Label: "Settle up", Icon: "wallet", Dock: true, Rows: []ui.Item{
		{Title: "Akvárium Klub", Value: "240 000 Ft"}, {Title: "Members", Value: "4"}, {Title: "Per member", Value: "60 000 Ft"},
	}},
	{ID: "me", Label: "My payouts", Icon: "payouts", Dock: true, Rows: []ui.Item{
		{Title: "Akvárium Klub", Value: "60 000 Ft"}, {Title: "Pécs", Value: "45 000 Ft"},
	}},
	{ID: "members", Label: "Members", Icon: "members", Dock: true, Rows: []ui.Item{
		{Title: "Nora Kiss", Value: "Vocals"}, {Title: "Dani Nagy", Value: "Guitar"}, {Title: "Eva Toth", Value: "Bass"}, {Title: "Peter Kovacs", Value: "Drums"},
	}},
	{ID: "expenses", Label: "Expenses", Icon: "coins"},
	{ID: "clients", Label: "Clients", Icon: "members", Rows: clients},
	{ID: "offers", Label: "Offers", Icon: "payouts", Rows: offers},
	{ID: "wallets", Label: "Wallets", Icon: "wallet"},
	{ID: "vehicles", Label: "Vehicles", Icon: "vehicles", Rows: []ui.Item{{Title: "Tour van", Value: "Ford Transit"}}},
	{ID: "about", Label: "Band profile", Icon: "music", Rows: []ui.Item{
		{Title: "Silver Pines", Value: "Budapest"}, {Title: "Currency", Value: "HUF"},
	}},
}

func overview(s *ui.Screen, entries []expense) {
	balances := map[string]int{wallets[0]: 850000, wallets[1]: 125000, wallets[2]: 180000}
	due := 0
	for _, e := range entries {
		balances[e.wallet] -= e.paid
		due += e.amount - e.paid
	}
	cash := 0
	for _, name := range wallets {
		cash += balances[name]
		if s.Current.ID == "wallets" {
			s.Balances = append(s.Balances, ui.Item{Title: name, Value: money(balances[name])})
		}
	}
	if s.Current.ID == "wallets" {
		return
	}
	s.Balances = []ui.Item{
		{Title: "Cash balance", Value: money(cash), Href: "/wallets"},
		{Title: "Owed to members", Value: money(240000), Detail: "Yours: 60 000 Ft", Href: "/settle"},
		{Title: "Owed by clients", Value: money(240000), Href: "/events?view=unpaid"},
		{Title: "Unpaid expenses", Value: money(due), Href: "/expenses?view=unpaid"},
	}
	income := ui.List{ID: "income", Label: "Income in 2026", Href: "/events"}
	amounts := []int{120, 180, 240, 160, 320, 480, 540, 420, 270, 180, 210, 180}
	for i, month := range []string{"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"} {
		income.Items = append(income.Items, ui.Item{Title: month, Value: money(amounts[i] * 1000), Percent: amounts[i] * 100 / 540})
	}
	s.Cards = []ui.List{
		{ID: "upcoming", Label: "Upcoming events", Href: "/events", Items: upcoming},
		{ID: "offers", Label: fmt.Sprintf("Open offers (%d)", len(offers)), Href: "/offers", Items: offers},
		income,
		{ID: "clients", Label: "Top clients in 2026", Href: "/clients", Items: clients},
	}
}
