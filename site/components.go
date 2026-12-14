package main

import "strings"

// A leading + marks a recipe, not a dedicated platform API. The template and
// filters use the same distinction; Bracket support is independent of it.
type equivalent string

func (e equivalent) Recipe() bool  { return strings.HasPrefix(string(e), "+") }
func (e equivalent) Label() string { return strings.TrimPrefix(string(e), "+") }

type matrixRow struct {
	Name              string
	IOS, Android, Web equivalent
	Support, Detail   string
}

type family struct {
	Name string
	Rows []matrixRow
}

var components = []family{
	{"Buttons and choices", []matrixRow{
		{"Button", "Button", "Button", "<button>", "Core", "text with a press action"},
		{"Image button", "Button with Image", "IconButton", "<input type=image> (submit)", "Core", "image with a press action"},
		{"Toggle button", "Toggle with .button style", "IconToggleButton", "+button, aria-pressed", "Gap", "Pressed state"},
		{"Floating action button", "+Button in overlay", "FloatingActionButton", "+fixed button", "Gap", "Floating placement"},
		{"Switch", "Toggle", "Switch", "<input type=checkbox switch> (falls back to checkbox)", "Core", "switch sends on or off"},
		{"Checkbox", "Toggle with .button style", "Checkbox", "<input type=checkbox>", "Core", "select-multiple with one option"},
		{"Tri-state checkbox", "+Button with three states", "TriStateCheckbox", "checkbox.indeterminate", "Gap", "Mixed state"},
		{"Checkbox group", "+Stack of toggles", "+Column of checkboxes", "+fieldset with checkboxes", "Core", "select-multiple, option"},
		{"Radio button", "Picker or toggles", "RadioButton", "<input type=radio>", "Core", "select-single, option"},
		{"Dropdown picker", "Picker, .menu style", "ExposedDropdownMenuBox", "<select>", "Core", "picker-field, picker-item"},
		{"Segmented control", "Picker, .segmented style", "SegmentedButton", "+styled radio group", "Partial", "Simple horizontal select-single on iOS"},
		{"Filter chip", "+Toggle with custom style", "FilterChip", "+styled checkbox", "Gap", "Chip styling"},
		{"Slider", "Slider", "Slider", "<input type=range>", "Gap", "Numeric value and step"},
		{"Range slider", "+Two coordinated sliders", "RangeSlider", "+two range inputs", "Gap", "Lower and upper bounds"},
		{"Stepper", "Stepper", "+Buttons and value", "<input type=number>", "Gap", "Increment and decrement"},
	}},
	{"Forms and pickers", []matrixRow{
		{"Form", "Form", "+Column with field state", "<form>", "Core", "form collects fields; Runtime submits"},
		{"Text field", "TextField", "OutlinedTextField", "<input type=text>", "Core", "text-field"},
		{"Multiline text", "TextField, vertical axis", "TextField, multiline", "<textarea>", "Core", "multiline=true"},
		{"Password", "SecureField", "SecureTextField", "<input type=password>", "Gap", "Concealed input"},
		{"Search", "searchable", "SearchBar", "<input type=search>", "Gap", "Query and clear action"},
		{"Email field", "+TextField, email keyboard", "+TextField, email keyboard", "<input type=email>", "Partial", "Keyboard hint only"},
		{"Autocomplete", "searchSuggestions", "+Dropdown with filtered options", "<datalist>", "Gap", "Suggestions"},
		{"Date picker", "DatePicker", "DatePicker", "<input type=date>", "Example", "fields:date in Book club"},
		{"Time picker", "DatePicker, hour and minute", "TimePicker", "<input type=time>", "Gap", "Local time"},
		{"Date range", "+Two date pickers", "DateRangePicker", "+two date inputs", "Gap", "Start and end"},
		{"Color picker", "ColorPicker", "+Palette and sliders", "<input type=color>", "Gap", "Color value"},
		{"File picker", "fileImporter", "OpenDocument", "<input type=file>", "Gap", "Local files and upload"},
		{"Photo picker", "PhotosPicker", "PickVisualMedia", "+file input, accept image/*", "Gap", "Media access"},
		{"Field error", "+Text beside field", "TextField.isError", "setCustomValidity()", "Partial", "Server returns text in form"},
	}},
	{"Menus and pop-ups", []matrixRow{
		{"Dropdown menu", "Menu", "DropdownMenu", "+popover with menu behavior", "Controls", "controls:menu"},
		{"Context menu", "contextMenu", "+Long press and DropdownMenu", "+contextmenu event and popup", "Gap", "Custom contextual actions"},
		{"Submenu", "Nested Menu", "+Linked dropdown menus", "+nested popovers", "Gap", "Nested actions"},
		{"Pop-up / popover", "popover", "Popup", "popover attribute", "Gap", "Anchored content"},
		{"Confirmation dialog", "confirmationDialog", "AlertDialog", "confirm()", "Core", "alert with cancel and confirm"},
		{"Custom modal dialog", "+sheet with custom content", "Dialog", "<dialog>.showModal()", "Gap", "Arbitrary dialog content"},
		{"Bottom sheet", "sheet", "ModalBottomSheet", "+bottom-aligned dialog", "Controls", "controls:sheet"},
		{"Full-screen modal", "fullScreenCover", "+Full-size Dialog", "+full-size dialog", "Gap", "Modal presentation"},
		{"Tooltip", "+Overlay with help text", "TooltipBox", "title (limited input support)", "Gap", "Focus and touch help"},
		{"Snackbar", "+Overlay with action", "Snackbar", "+status region with action", "Gap", "Transient feedback"},
	}},
	{"Disclosure and scrolling", []matrixRow{
		{"Disclosure", "DisclosureGroup", "+Button and conditional content", "<details> and <summary>", "Partial", "toggle changes visibility only"},
		{"Accordion (one open)", "+Linked DisclosureGroups", "+Shared expanded row state", "<details name> group", "Gap", "Exclusive expansion and state"},
		{"Vertical scroller", "ScrollView", "verticalScroll", "overflow-y: auto", "Host", "Host scrolls the screen"},
		{"Horizontal scroller", "ScrollView, horizontal", "horizontalScroll", "overflow-x: auto", "Gap", "Scrollable row"},
		{"Scrollbar", "scrollIndicators", "+Draw from scroll state", "overflow: scroll", "Host", "Platform defaults"},
		{"Pull to refresh", "refreshable", "PullToRefreshBox", "+gesture and reload", "Gap", "Refresh action"},
		{"Pager", "TabView, .page style", "HorizontalPager", "scroll-snap-type", "Gap", "Snap to page"},
		{"Carousel", "+ScrollView with snapping", "HorizontalMultiBrowseCarousel", "+scroll snap and controls", "Gap", "Browse items"},
		{"Scroll to item", "ScrollViewReader", "scrollToItem", "scrollIntoView()", "Gap", "Scroll target"},
	}},
	{"Lists and data", []matrixRow{
		{"List", "List", "LazyColumn", "<ul> or <ol>", "Core", "list, item, items"},
		{"Sectioned list", "List with Section", "+LazyColumn with headings", "+sections with headings and lists", "Core", "section-list, section-title"},
		{"List row", "+Stack in List", "ListItem", "<li>", "Core", "item with key"},
		{"Sticky heading", "pinnedViews", "stickyHeader", "position: sticky", "Gap", "Titles scroll with rows"},
		{"Virtualized rows", "List", "LazyColumn", "+windowed DOM rows", "Partial", "Plain top-level lists in RemoteScreen"},
		{"Swipe actions", "swipeActions", "SwipeToDismissBox", "+pointer gestures and buttons", "Gap", "Row actions"},
		{"Row reordering", "onMove", "+Drag and update list", "+drag and keyboard controls", "Gap", "Reorder action"},
		{"Tree", "OutlineGroup", "+Recursive expandable rows", "+nested disclosures", "Gap", "Hierarchical rows"},
		{"Data table", "Table", "+Grid with row semantics", "<table>", "Gap", "Column headers and cells"},
		{"Pagination", "+Page buttons", "+Page buttons", "+navigation links", "Partial", "navigate replaces the document"},
	}},
	{"Layout", []matrixRow{
		{"Vertical stack", "VStack", "Column", "flex-direction: column", "Core", "view"},
		{"Horizontal stack", "HStack", "Row", "flex-direction: row", "Core", "view with flexDirection=row"},
		{"Overlay stack", "ZStack", "Box", "+overlapping grid items", "Gap", "Layering"},
		{"Grid", "Grid", "LazyVerticalGrid", "display: grid", "Gap", "Rows and columns"},
		{"Wrapping row", "+Custom Layout", "FlowRow", "flex-wrap: wrap", "Gap", "Wrap children"},
		{"Flexible spacer", "Spacer", "Spacer with weight", "flex-grow", "Gap", "Fill free space"},
		{"Divider", "Divider", "HorizontalDivider", "<hr>", "Gap", "Separator"},
		{"Card", "GroupBox", "Card", "+styled article", "Example", "books:featured in Book club"},
		{"Split view", "NavigationSplitView", "ListDetailPaneScaffold", "+responsive grid", "Gap", "List and detail panes"},
		{"Safe area", "safeAreaInset", "safeDrawingPadding", "env(safe-area-inset-*)", "Host", "Host handles insets"},
	}},
	{"Navigation", []matrixRow{
		{"Link to screen", "NavigationLink", "NavController.navigate", "<a href>", "Runtime", "push or navigate"},
		{"Back", "dismiss", "popBackStack", "history.back()", "Runtime", "Pop first, then reload remote screens"},
		{"External link", "Link", "UriHandler.openUri", "<a href>", "Gap", "Runtime stays on origin"},
		{"Top app bar", "navigationTitle and toolbar", "TopAppBar", "+header with navigation", "Partial", "header is a stack"},
		{"Bottom navigation", "TabView", "NavigationBar", "+fixed nav with links", "Host", "App supplies the tab bar"},
		{"Tabs", "TabView", "PrimaryTabRow", "+tablist and panels", "Gap", "Switch panels"},
		{"Side drawer", "+Slide-in overlay", "ModalNavigationDrawer", "+side-aligned dialog", "Gap", "Navigation panel"},
		{"Navigation rail", "+Sidebar list", "NavigationRail", "+vertical nav", "Gap", "Persistent destinations"},
		{"Breadcrumbs", "+Row of links", "+Row of actions", "+nav with ordered list", "Gap", "Location trail"},
		{"Share", "ShareLink", "+ACTION_SEND intent", "navigator.share()", "Gap", "System share sheet"},
	}},
	{"Content and feedback", []matrixRow{
		{"Plain text", "Text", "Text", "Text node", "Core", "text"},
		{"Heading", "accessibilityAddTraits(.isHeader)", "heading()", "<h1> to <h6>", "Partial", "Section titles only"},
		{"Rich text", "AttributedString", "AnnotatedString", "Inline HTML", "Gap", "Inline spans"},
		{"Image", "Image", "Image", "<img>", "Core", "image, bundled or inline PNG/JPEG"},
		{"Remote image", "AsyncImage", "+Network loader and Image", "<img src>", "Gap", "URL fetching"},
		{"Icon", "Image(systemName:)", "Icon", "<svg>", "Gap", "Symbol mapping"},
		{"Badge", "badge", "Badge", "+styled text", "Host", "App styles the status label"},
		{"Progress bar", "ProgressView", "LinearProgressIndicator", "<progress>", "Gap", "Determinate progress"},
		{"Spinner", "ProgressView", "CircularProgressIndicator", "+animated status", "Gap", "Indeterminate progress"},
		{"Gauge", "Gauge", "+Canvas with range semantics", "<meter>", "Gap", "Value within bounds"},
		{"Empty state", "ContentUnavailableView", "+Icon and message", "+heading and message", "Partial", "Show text when empty"},
		{"Video", "VideoPlayer", "Media3 Player", "<video>", "Gap", "Playback"},
		{"Chart", "Swift Charts", "+Canvas with accessible data", "+SVG with accessible data", "Gap", "Data visualization"},
	}},
}
