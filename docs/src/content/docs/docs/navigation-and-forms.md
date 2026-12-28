---
title: Navigation and forms
sidebar:
  order: 4
---

## Change a screen offline

Give the element an `id` and use it as the action’s `target`. These actions need only the renderer.

```xml
<text action="toggle" target="prompt">Writing prompt</text>
<text id="prompt" hide="true">Which scene stayed with you?</text>
<form id="notes">
  <text-field id="note" name="note" placeholder="Notes"/>
</form>
<text action="set-value" target="note" new-value="">Clear note</text>
```

**Writing prompt** shows or hides the question. Use `show` and `hide` for separate buttons. **Clear note** edits the field without submitting the form.

## Highlight the primary action

Give actionable `text` a `buttonStyle="prominent"` style to use a prominent SwiftUI button or the standard filled Material button. Add `width="100%"` to fill the available width. The platform supplies the shape, colors and press feedback.

```xml
<styles>
  <style id="primary" buttonStyle="prominent" width="100%"/>
</styles>
<body>
  <text style="primary" action="push" href="/books/new">Add book</text>
</body>
```

To change just this button’s colors, set `tintColor` for the fill and `color` for a contrasting label on the same style. For example, `tintColor="#173C32" color="#FFFFFF"` gives a dark green button with white text in both themes.

## Use filled fields

Set `fieldStyle="filled"` on a shared style for text fields and pickers. Use `placeholder` as the label. It stays visible after entry. Multiline fields start with room for three lines and grow with the text.

```xml
<styles>
  <style id="field" fieldStyle="filled"/>
</styles>
<body>
  <form id="review">
    <text-field style="field" name="title" placeholder="Book title"/>
    <picker-field style="field" name="format" placeholder="Format" value="print">
      <picker-item value="print" label="Print"/>
      <picker-item value="audio" label="Audio"/>
    </picker-field>
    <text-field style="field" name="notes" placeholder="Notes" multiline="true"/>
  </form>
</body>
```

## Search a long list

Set `searchable="true"` on a `picker-field` to open a sheet on iOS or a dialog on Android. This works offline with just the renderer.

```xml
<form id="visit">
  <picker-field name="branch" placeholder="Bookstore" value="harbor"
                searchable="true" search-label="Find a bookstore"
                empty-label="No matching bookstores" cancel-label="Cancel" clear-label="Clear">
    <picker-item value="harbor" label="Harbor Books"/>
    <picker-item value="central" label="Café Central"/>
    <picker-item value="west" label="West End (closed)" disabled="true"/>
  </picker-field>
  <text bind="branch"/>
</form>
```

Typing **cafe** finds **Café Central**. Picking it sets `branch` to `central`. Clearing the search or dismissing the picker leaves the draft alone. Use distinct values, including an empty value for an explicit “None” option. Hidden items stay out of the list. Android uses `clear-label`; iOS supplies its own search controls.

For free text and remote queries, see [Search over HTTP](/plugins/inputs#search-over-http).

## Tint a switch

Use the same style for a switch and the switches on optional date and time fields. `switchTintColor` sets the track when on, without changing text or picker colors. Android also accepts `switchThumbColor` for the on-state thumb. iOS uses its native thumb.

```xml
<styles>
  <style id="toggle" switchTintColor="#23724A" switchThumbColor="#FFFFFF"/>
</styles>
<body>
  <form id="reminder">
    <switch style="toggle" name="enabled" label="Remind me" value="on"/>
    <ui:time xmlns:ui="urn:bracket:controls" style="toggle" name="time" label="Time" optional="true"/>
  </form>
</body>
```

## Share a value

```xml
<form id="book">
  <text-field name="title" value="Kindred"/>
  <text bind="title"/>
</form>
```

The text updates as you type. An unnamed input with `bind="title"` can edit the same value. Only the named field submits. Bindings stay inside the form and work offline, including with [custom fields](/plugins/custom-plugins).

## Show a live total

Use `sum` on text for whole numbers. List field names separated by spaces.
Prefix a name with `-` to subtract it from the running total. The result is
display-only: recalculate it on the server when saving.

```xml
<form id="order">
  <text-field name="books" keyboard-type="number-pad"/>
  <text-field name="returns" keyboard-type="number-pad"/>
  <text sum="books -returns" initial="12" grouping="," suffix=" copies"/>
  <text sum="-books returns" initial="-12" positive-only="true" prefix="Short by "/>
</form>
```

Missing or invalid integers count as zero. `positive-only` hides results at
or below zero. Overflow displays a dash.

## Save from the toolbar

In a native header, reference a form on the current screen by ID. Leave the
icon off to show the label. The action sends the same fields as a button inside
the form.

```xml
<header xmlns:ui="urn:bracket:controls" title="Order">
  <ui:actions>
    <item label="Save" form="order" action="replace" verb="post" target="order" href="/orders"/>
  </ui:actions>
</header>
```

When a server returns a revised draft rather than a saved record, set
`dirty="true"` on the replacement form to keep its discard confirmation active.

## Load a remote screen

Add `BracketRuntime` or `:runtime` for HTTP. Create a runtime for the initial URL and pass it to `RemoteScreen`. Keep it alive across redraws with `@StateObject` or an Android `ViewModel`.

The top progress indicator is off by default. Set `<screen show-progress="true">` on the screen that starts a request to show it while loading or saving. The runtime still blocks duplicate taps and reports errors either way.

**SwiftUI**

```swift
import SwiftUI
import BracketRuntime

struct Shelf: View {
    @StateObject private var runtime = Runtime(
        origin: URL(string: "https://example.org/books")!
    )
    var body: some View { RemoteScreen(runtime) }
}
```

**Compose**

```kotlin
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime

class ShelfRuntime : Runtime("https://example.org/books")

// In a ComponentActivity:
private val runtime by viewModels<ShelfRuntime>()
// Inside setContent:
RemoteScreen(runtime)
```

## Submit and replace a form

The runtime requests `application/vnd.hyperview+xml`. Put this form inside the screen’s `body`:

```xml
<form id="pick">
  <text-field name="title" placeholder="Book title"/>
  <text action="replace" verb="post" href="/preview"
        target="pick">Preview</text>
</form>
```

Entering **Dune** and tapping **Preview** posts `title=Dune`. Return a standalone fragment with the same ID and the media type `application/vnd.hyperview_fragment+xml`.

```xml
<form xmlns="https://hyperview.org/hyperview" id="pick">
  <text-field name="title" value="Dune" placeholder="Book title"/>
  <text>Next pick: Dune</text>
  <text action="replace" verb="post" href="/preview"
        target="pick">Preview</text>
</form>
```

Use `verb="put"` to update an existing resource. To show a new page after saving, return `303 See Other` with a same-origin `Location`. Bracket requests that document with a GET.

When the form is inside a presented screen, add `dismiss="true"` to the
`action="replace" verb="post"` action to apply that redirect in the presenter
instead of leaving the destination behind the sheet. Use `redirect="push"` for
a new record when Back should return to the presenting screen:

```xml
<text action="replace" verb="post" href="/preview"
      target="pick" dismiss="true" redirect="push">Create</text>
```

On a `303`, Bracket dismisses the presented runtime and navigates its presenter
to the redirect. `redirect="push"` opens the destination above the presenter,
so Back returns to it with a fresh GET. Without that option, an already visible
destination is refreshed, and a match with the previous entry returns to that
entry. Without a presenter, the redirect behaves normally. Other responses,
including fragment updates and validation errors, do not dismiss the screen.
The POST is never replayed.

## Review a draft in a sheet

Use `action="present" verb="post" presentation="sheet"` together to post the current form without replacing it.

```xml
<form id="book">
  <text-field name="title" placeholder="Book title"/>
  <text action="present" verb="post" presentation="sheet" href="/books/review">Review</text>
</form>
```

For the review request, return `200 OK` with a full `application/vnd.hyperview+xml` document, not a fragment. Bracket opens it in a separate child runtime. Canceling the sheet leaves the original draft intact.

Include the values to save in the sheet’s own form. Use `action="replace" verb="post" dismiss="true"` for **Confirm**. Return a replacement form fragment for validation errors. On success, return `303 See Other` with a same-origin `Location` to dismiss the sheet and navigate the presenter.

## Handle the form in Go

Register this handler on a Go `http.ServeMux`. It reads the same form data from a browser or a native app. `WebPreview` and `NativePreview` are separate [templ views](/reference/go-and-templ) of the same title.

```go
mux.HandleFunc("POST /preview", func(w http.ResponseWriter, r *http.Request) {
    if err := r.ParseForm(); err != nil {
        http.Error(w, "Invalid form", http.StatusBadRequest)
        return
    }
    title := strings.TrimSpace(r.PostForm.Get("title"))
    if title == "" {
        http.Error(w, "Enter a title", http.StatusUnprocessableEntity)
        return
    }
    views := brackethttp.Views{
        HTML: WebPreview(title),
        HXML: NativePreview(title),
    }
    views.Respond(w, r, true)
})
```

`true` requests a fragment. For the native response, `NativePreview` renders the `pick` form above. A `422` keeps the draft and shows **Not saved**. To show a specific message beside the field, render it in the form and return `200` instead.

See the [Book club handler](/source/examples/plain/main.go) and [form template](/source/examples/plain/shelf.templ) for a working native example.

## Return to a list

Use `navigate` for filters and page links. Use `push` for a book. Put the full query in each page link so Back can fetch the same results.

```xml
<text action="navigate" href="/books?genre=fiction&amp;page=2">Next page</text>
<text action="push" href="/books/42">Kindred</text>
```

`RemoteScreen` uses the platform’s navigation stack. Use system Back or add `<text action="back">Books</text>`. A remote list reloads after you return. If the refresh fails, tap **Retry** on the list.

To share drafts without a request, use `action="push" href="#details"` with a sibling screen named `details`. See [Book club](/examples/book-club).

For native forms presented in a sheet, add `discard-title` to the form to
confirm dismissal after an edited value changes. `discard-label` and
`cancel-label` customize the two actions:

```xml
<form id="profile" discard-title="Discard your changes?"
      discard-label="Discard" cancel-label="Keep editing">
  ...
</form>
```

The native confirmation applies to the sheet's Close and Back controls.
Interactive dismissal is disabled while values have changed because SwiftUI
cannot reliably present a confirmation from a swipe gesture. Untouched forms
dismiss immediately. A successful `dismiss="true"` form submission dismisses
directly, without a confirmation. Forms without `discard-title` retain the
default dismissal behavior.

## Submit multiple choices

Add a group like this inside the form. To keep the choices after a preview, return the group in the replacement form with `selected="true"` on the submitted options.

```xml
<view>
  <text>Discuss</text>
  <text action="select-all" target="topics">All</text>
  <text action="unselect-all" target="topics">None</text>
  <select-multiple id="topics" name="topic">
    <option value="Story" selected="true"><text>Story</text></option>
    <option value="Characters"><text>Characters</text></option>
  </select-multiple>
</view>
```

Selecting both sends `topic=Story&topic=Characters`. Clearing both omits `topic`. In Go, call `r.ParseForm()` and read `r.PostForm["topic"]` to get all the values. Use `select-single` when only one choice is allowed.

## Toggle a group of choices

Set `group-label` on `select-multiple` to add a group checkbox. Use `group-subtitle` for a second line. The checkbox reflects the visible, enabled options: all selected, none selected or partially selected. Customize the spoken states with `group-on-label`, `group-off-label` and `group-mixed-label`, respectively.

Tapping a partial or empty selection selects all eligible options. Tapping a full selection clears them. Hidden and disabled options keep their values. Only the options submit, not the group checkbox.

Give each group a distinct `name` in the form. Every option `value` must be unique within its group, including hidden and disabled options. Duplicates disable editing for the entire group.

Set `max-selected` on the form to cap selections across all `select-multiple` fields. If selecting the whole group would exceed the limit, the group checkbox is disabled rather than selecting a subset.

## Recover from a failed request

`RemoteScreen` shows recovery actions. In a custom host, add `RuntimeNotice(runtime)` or switch on `runtime.issue`.

- **Retry** repeats the failed GET. A failed forward request keeps the current page and drafts. A failed refresh after Back stays on the returned route.
- **Not saved** means the server rejected the write with `422`. Correct the draft and submit again. For field errors, return a `200` form fragment with the draft and messages instead.
- **Dismiss** clears a write notice without resubmitting. If the result is unknown, check the server’s state first.
