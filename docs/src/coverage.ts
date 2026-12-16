import type { Coverage } from './catalog'

const core = { ios: 'Core', android: 'Core' } as const
const club = { example: 'book-club' } as const
const controls = { ...club, ios: 'Controls', android: 'Controls', href: '/plugins/controls' } as const
const layout = { ...core, href: '/reference#layout-and-styling' }
const forms = '/docs/navigation-and-forms'

// Fragments go in a screen's body. Include the screen when a named style is required.
function styled(attributes: string, body: string) {
  return `<screen xmlns="https://hyperview.org/hyperview">
  <styles>
    <style id="demo" ${attributes}/>
  </styles>
  <body>${body}</body>
</screen>`
}

const row = 'flexDirection="row"'
const pair = '<view style="demo"><text>One</text><text>Two</text></view>'
const note = '<text style="demo">Reading notes</text>'
const cover = styled('width="80" height="112"', '<image id="Solaris" style="demo" source="./covers/solaris.png" action="toggle" target="year"/><text id="year" hide="true">1961</text>')

function group(guide: string, status: 'Controls' | 'Device' = 'Controls') {
  return (detail: string, body: string, only?: 'ios' | 'android'): Coverage => ({
    ios: only === 'android' ? 'None' : status,
    android: only === 'ios' ? 'None' : status,
    href: `/plugins/${guide}`, example: 'catalog', detail,
    hxml: `<view xmlns:ui="urn:bracket:controls"${only ? ` platform="${only}"` : ''}>\n  ${body}\n</view>`,
  })
}
const layouts = group('layouts')
const inputs = group('inputs')
const pickers = group('pickers')
const presentations = group('presentations')
const scrolling = group('scrolling')
const data = group('data-views')
const navigation = group('navigation')
const feedback = group('feedback')
const links = group('navigation', 'Device')
const media = group('media', 'Device')
const selection = group('selection', 'Device')
const interactions = group('interactions', 'Device')
const books = '<text>Kindred</text><text>Beloved</text>'
const options = '<item label="Books" action="push" href="/books"/><item label="Authors" action="push" href="/authors"/>'
const tabs = '<item label="New"><text>New books</text></item><item label="Saved"><text>Saved books</text></item>'
const records = '<item key="a"><text>Kindred</text></item><item key="b"><text>Beloved</text></item>'
const toggle = '<behavior action="toggle" target="note"/>'
const hidden = '<text id="note" hide="true">Chapter 3</text>'
const scroll = '<ui:scroll max-height="80" scroll-to="end"><spacer min="160"/><text id="end">End</text></ui:scroll>'

export const coverage: Record<string, Coverage> = {
  Button: { ...core, detail: 'Give text a press action.', href: forms,
    hxml: '<view><text action="toggle" target="note">Notes</text><text id="note" hide="true">Chapter 3</text></view>' },
  'Image button': { ...core, detail: 'Press a cover to reveal its year.', example: 'reading', hxml: cover },
  'Toggle button': inputs('Toggle a named value.', '<ui:toggle-button name="saved" label="Saved" value="off"/>'),
  'Floating action button': navigation('Overlay an action on its content.', '<ui:fab label="Add" action="push" href="/new"><text>Books</text></ui:fab>'),
  'Tri-state checkbox': inputs('Cycle through off, on and mixed.', '<ui:tri-state name="read" label="Read" value="mixed"/>'),
  'Filter chip': inputs('An on/off field.', '<ui:chip name="fiction" label="Fiction" value="on"/>'),
  Switch: { ...core, ...club, detail: 'Sends on or off.', hxml: '<switch name="bring"/>' },
  'Checkbox group': { ios: 'None', android: 'Core', ...club, detail: 'Multiple choices. iOS uses toggle buttons instead.',
    hxml: '<select-multiple name="topic"><option value="Story"><text>Story</text></option><option value="Cast"><text>Cast</text></option></select-multiple>' },
  'Radio button': { ios: 'None', android: 'Core', ...club, detail: 'Single choice. iOS uses toggles or a segmented picker.',
    hxml: '<select-single name="format"><option value="print"><text>Print</text></option><option value="audio"><text>Audio</text></option></select-single>' },
  'Dropdown picker': { ...core, detail: 'Choose a labeled value.',
    hxml: '<picker-field name="format" value="print"><picker-item value="print" label="Print"/><picker-item value="audio" label="Audio"/></picker-field>' },
  'Segmented control': { ios: 'Core', android: 'None', ...club, detail: 'Simple horizontal choices use segments on iOS. Android shows radio buttons.',
    hxml: styled(row, '<select-single name="format" style="demo"><option value="print"><text>Print</text></option><option value="audio"><text>Audio</text></option></select-single>') },
  Slider: inputs('Choose a number within bounds.', '<ui:slider name="pages" label="Pages" min="5" max="60" step="5" value="20"/>'),
  'Range slider': inputs('Submit the endpoints as one comma-separated value.', '<ui:range-slider name="price" label="Price" value="10,40"/>'),
  Stepper: inputs('Increment or decrement a number.', '<ui:stepper name="count" label="Books" value="2"/>'),

  Form: { ...core, ...club, detail: 'Collects named fields. Runtime submits them.', href: forms,
    hxml: '<form id="edit"><text-field name="title"/></form>' },
  'Text field': { ...core, detail: 'Single-line input.', hxml: '<text-field name="title" placeholder="Title"/>' },
  'Multiline text': { ...core, detail: 'Accepts line breaks.', example: 'reading', hxml: '<text-field name="note" multiline="true"/>' },
  'Rich text editor': {
    ios: 'Rich text', android: 'Rich text', href: '/plugins/rich-text', example: 'catalog',
    detail: 'Edit or display short HTML notes. Experimental.',
    hxml: '<form xmlns:rich="urn:bracket:rich-text" xmlns:bind="urn:bracket:bind" id="book">\n  <rich:editor name="notes" label="Notes"/>\n  <rich:text bind:value="notes"/>\n</form>',
  },
  Password: { ...core, detail: 'Masks a single line of text.', hxml: '<text-field name="password" secure="true"/>' },
  'Email field': { ...core, limited: true, detail: 'Email keyboard only. Validate in the app.',
    hxml: '<text-field name="email" keyboard-type="email-address"/>' },
  Search: inputs('Search text with a clear button.', '<ui:search name="book" placeholder="Title"/>'),
  Autocomplete: inputs('Match local suggestions by label or value.', '<ui:search name="book" autocomplete="true"><option value="Kindred" label="Kindred"/></ui:search>'),
  'Date picker': pickers('Choose a calendar day.', '<ui:date name="date" label="Visit" value="2026-12-20"/>'),
  'Time picker': pickers('Submit 24-hour time.', '<ui:time name="time" label="Arrival" value="14:30"/>'),
  'Date range': pickers('Two calendar days separated by a slash.', '<ui:date-range name="days" label="Visit" value="2026-12-20/2026-12-27"/>'),
  'Color picker': pickers('Choose an RGB color.', '<ui:color name="color" label="Bookmark" value="#356859"/>'),
  'File picker': selection('Select a file name without uploading its contents.', '<ui:file-picker name="file" label="Choose file"/>'),
  'Photo picker': selection('Preview a selected image locally.', '<ui:photo-picker name="cover" label="Choose cover"/>'),
  Fieldset: layouts('Group fields under a label.', '<ui:fieldset label="Notes"><text-field name="note"/></ui:fieldset>'),
  'Field error': { ios: 'Runtime', android: 'Runtime', ...club, limited: true, detail: 'Return a form fragment with error text beside the field.', href: `${forms}#submit-and-replace-a-form`,
    hxml: '<form id="book"><text-field name="title"/><text>Enter a title.</text><text action="replace" verb="post" href="/books" target="book">Save</text></form>' },
  'Output value': { ...core, detail: 'Show a field’s current value in the same form.', href: `${forms}#share-a-value`,
    hxml: '<form id="book"><text-field name="title"/><text bind="title"/></form>' },

  'Dropdown menu': { ...controls, detail: 'Text actions become menu items.',
    hxml: '<view xmlns:ui="urn:bracket:controls"><ui:menu label="Actions"><text action="toggle" target="note">Toggle notes</text></ui:menu><text id="note">Chapter 3</text></view>' },
  'Confirmation dialog': { ...core, ...club, detail: 'Confirm or cancel a press action.',
    hxml: `<view xmlns:alert="https://hyperview.org/hyperview-alert">
  <text>Hide note
    <behavior action="alert" alert:title="Hide note?">
      <alert:option alert:label="Cancel" alert:style="cancel"/>
      <alert:option alert:label="Hide" action="hide" target="note"/>
    </behavior>
  </text>
  <text id="note">Chapter 3</text>
</view>` },
  'Bottom sheet': { ...controls, detail: 'Open nested content in a native sheet.',
    hxml: '<ui:sheet xmlns:ui="urn:bracket:controls" label="Details"><text>Thursday at 6 pm</text></ui:sheet>' },
  'Context menu': presentations('Hold a label to see actions.', `<ui:context-menu label="Book"><text action="toggle" target="note">Note</text></ui:context-menu>${hidden}`),
  Submenu: presentations('Nest actions inside a menu.', `<ui:menu label="Book"><ui:submenu label="More"><text action="toggle" target="note">Note</text></ui:submenu></ui:menu>${hidden}`),
  'Pop-up / popover': presentations('Show content from a button.', '<ui:popover label="Hours"><text>9 to 5</text></ui:popover>'),
  'Custom modal dialog': presentations('Present custom content with a dismiss button.', '<ui:dialog label="Details" title="Visit"><text>Thursday</text></ui:dialog>'),
  'Full-screen modal': presentations('Present content over the full screen.', '<ui:full-screen label="Read"><text>Chapter 1</text></ui:full-screen>'),
  Tooltip: presentations('Tap for help.', '<ui:tooltip label="Help" message="Ask a bookseller."/>'),
  Snackbar: presentations('Show a dismissible message.', '<ui:snackbar message="Saved"/>'),
  'Inspector panel': presentations('Present a SwiftUI inspector.', '<ui:inspector label="Details"><text>Hardcover</text></ui:inspector>', 'ios'),
  Disclosure: scrolling('Expand or collapse a group.', '<ui:disclosure label="Hours"><text>9 to 5</text></ui:disclosure>'),
  'Accordion (one open)': scrolling('Expand one child at a time.', '<ui:accordion><view label="New"><text>Kindred</text></view><view label="Saved"><text>Beloved</text></view></ui:accordion>'),
  'Vertical scroller': scrolling('Bound a scrolling region by height.', scroll),
  'Horizontal scroller': scrolling('Scroll children sideways.', `<ui:scroll axis="horizontal">${books}</ui:scroll>`),
  Scrollbar: scrolling('Show scroll position in a vertical scroller.', scroll),
  'Pull to refresh': scrolling('Pull to send the first child behavior.', '<ui:refresh><text>Pull for books</text><behavior action="navigate" href="/books"/></ui:refresh>'),
  Pager: scrolling('Swipe between pages or use buttons.', `<ui:pager height="200">${books}</ui:pager>`),
  Carousel: scrolling('Browse a horizontal row of cards.', `<ui:carousel>${books}</ui:carousel>`),
  'Scroll to item': scrolling('Jump to a direct child by ID.', scroll),
  'Collapsing toolbar': scrolling('Collapse the header as content scrolls.', '<ui:collapsing-toolbar title="Books"><spacer min="500"/></ui:collapsing-toolbar>', 'android'),
  'Resizable panel': layouts('Drag a divider between two panes.', `<ui:resizable>${books}</ui:resizable>`),

  List: { ...core, detail: 'Use stable keys for list rows.', example: 'reading', hxml: '<list><item key="a"><text>Item</text></item></list>' },
  'Sectioned list': { ...core, detail: 'Interleave headings and keyed items.', example: 'reading',
    hxml: '<section-list><section-title><text>Today</text></section-title><item key="a"><text>Item</text></item></section-list>' },
  'Sticky heading': data('Pin a heading inside a bounded list.', `<ui:sticky-list><section><section-title><text>Books</text></section-title>${records}</section></ui:sticky-list>`),
  'Virtualized rows': { ...core, limited: true, detail: 'Plain top-level lists in a scrollable screen.', href: '/reference', hxml: `<list>${records}</list>` },
  Pagination: data('Page through local rows.', `<ui:pages page-size="1">${records}</ui:pages>`),
  'Swipe actions': data('Swipe a row to reveal or run its action.', `<ui:swipe><item action-label="Note"><text>Kindred</text>${toggle}</item></ui:swipe>${hidden}`),
  'Row reordering': data('Reorder keyed rows locally by dragging or using buttons.', `<ui:reorder>${records}</ui:reorder>`),
  Tree: data('Expand nested branches.', '<ui:tree><view><text>Books</text><view><text>Fiction</text></view></view></ui:tree>'),
  'Data table': data('Scroll labeled columns horizontally.', '<ui:table><headers><header>Title</header><header>Year</header></headers><item><text>Kindred</text><text>1979</text></item></ui:table>'),

  'Vertical stack': { ...layout, detail: 'Views stack vertically by default.', hxml: '<view><text>One</text><text>Two</text></view>' },
  'Horizontal stack': { ...layout, detail: 'Set flexDirection to row.', hxml: styled(row, pair) },
  Grid: layouts('Arrange children in equal-width columns.', `<ui:grid columns="2" gap="12">${books}</ui:grid>`),
  'Overlay stack': layouts('Layer children with a shared alignment.', '<ui:overlay alignment="bottom-trailing"><view><text>Reading list</text><spacer min="32"/></view><ui:badge>3</ui:badge></ui:overlay>'),
  'Wrapping row': layouts('Wrap items onto new lines.', `<ui:wrap gap="8">${books}</ui:wrap>`),
  'Split view': layouts('Place panes side by side. iOS can stack them.', `<ui:split>${books}</ui:split>`),
  'Flexible spacer': { ...layout, ...club, detail: 'Fills spare width in a row. Elsewhere reserves its minimum height.',
    hxml: styled(row, '<view style="demo"><text>Start</text><spacer min="8"/><text>End</text></view>') },
  Divider: { ...layout, ...club, detail: 'Horizontal hairline.', hxml: '<divider/>' },
  'Spacing and alignment': { ...layout, ...club, detail: 'Set the gap and cross-axis alignment.', hxml: styled(`${row} gap="8" alignItems="center"`, pair) },
  Padding: { ...layout, ...club, detail: 'Horizontal and vertical values override padding.', hxml: styled('padding="8" paddingHorizontal="16"', note) },
  Card: { ...layout, ...club, detail: 'Style a view with padding, a background and rounded corners.',
    hxml: styled('padding="16" backgroundColor="surfaceVariant" cornerRadius="14"', '<view style="demo"><text>Next pick</text><divider/><text>Dune</text></view>') },
  'Safe area': layouts('Reserve a safe edge for a fixed bar in a scrolling panel.', `<ui:safe-area max-height="160">${books}<text inset="true">2 books</text></ui:safe-area>`),
  'Semantic colors': { ...layout, ...club, detail: 'Use primary, secondary, accent, surface or surfaceVariant.', hxml: styled('color="secondary" backgroundColor="surface"', note) },
  'Rounded corners and borders': { ...layout, ...club, detail: 'Clip content and draw a border.', hxml: styled('cornerRadius="8" borderWidth="1" borderColor="accent" padding="12"', note) },
  Typography: { ...layout, detail: 'Choose a role, size, weight and font family.', hxml: styled('fontRole="title" fontFamily="serif" fontWeight="semibold"', note) },
  'Text alignment and limits': { ...layout, detail: 'Align lines and cap the line count.', hxml: styled('textAlign="end" numberOfLines="2"', note) },
  'Liquid Glass': layouts('Glass on iOS 26+, material on older versions.', '<ui:glass><text>New books</text></ui:glass>', 'ios'),
  'Dynamic color': layouts('Use wallpaper colors on Android 12+.', '<ui:dynamic-color><ui:badge>New</ui:badge></ui:dynamic-color>', 'android'),

  'Link to screen': { ios: 'Runtime', android: 'Runtime', ...club, detail: 'Push a screen or replace the current one.', href: forms,
    hxml: '<text action="push" href="/books/42">Book</text>' },
  Back: { ios: 'Runtime', android: 'Runtime', detail: 'Pop, then reload remote screens.', href: forms, hxml: '<text action="back">Back</text>' },
  'External link': links('Open an HTTPS link outside the runtime.', '<ui:link href="https://example.com" label="Visit"/>'),
  Share: links('Open the system share sheet.', '<ui:share label="Share" text="Read Kindred"/>'),
  'Top app bar': navigation('Show an inline title and actions.', '<ui:bar title="Books"><text action="push" href="/new">New</text></ui:bar>'),
  'Bottom navigation': navigation('Place an action bar below content.', `<ui:bottom-bar>${options}</ui:bottom-bar>`),
  'Side drawer': navigation('Open a panel of actions.', `<ui:drawer label="Browse">${options}</ui:drawer>`),
  Tabs: navigation('Switch between local panels.', `<ui:tabs>${tabs}</ui:tabs>`),
  'Navigation rail': navigation('Show destinations beside a panel.', `<ui:rail>${tabs}</ui:rail>`, 'android'),
  Breadcrumbs: navigation('Render a trail of actions.', `<ui:breadcrumbs>${options}</ui:breadcrumbs>`),
  'Plain text': { ...core, detail: 'Literal or bound text.', hxml: '<text>Hello</text>' },
  Heading: { ...core, limited: true, detail: 'Section titles have heading semantics.', example: 'reading',
    hxml: '<section-list><section-title><text>Books</text></section-title></section-list>' },
  Image: { ...core, example: 'reading', detail: 'Bundled or inline PNG and JPEG with explicit dimensions.',
    hxml: styled('width="80" height="112"', '<image style="demo" source="./covers/solaris.png"/>') },
  'Rich text': feedback('Emphasize inline text spans.', '<ui:rich-text><text>Read </text><text weight="bold">Kindred</text></ui:rich-text>'),
  Icon: feedback('Use an SF Symbol and an Android glyph.', '<ui:icon name="star.fill" glyph="★" label="Favorite"/>'),
  Badge: feedback('Show a short label or count.', '<ui:badge>3</ui:badge>'),
  'Progress bar': feedback('Show progress from 0 to 1.', '<ui:progress value="0.6" label="Reading"/>'),
  Spinner: feedback('Indicate work in progress.', '<ui:spinner label="Loading"/>'),
  Gauge: feedback('Show a value from 0 to 100.', '<ui:gauge label="Goal" value="75"/>'),
  'Empty state': feedback('Describe an empty collection.', '<ui:empty title="No saved books" message="Save a title to see it here."/>'),
  'Error notice': feedback('Display a message inline.', '<ui:notice>Could not save your note.</ui:notice>'),
  Chart: feedback('Compare labeled bars from 0 to 100.', '<ui:chart><item label="Fiction" value="80"/><item label="Poetry" value="20"/></ui:chart>'),
  'Remote image': media('Fetch an HTTPS image from an allowed host.', '<ui:remote-image source="https://images.example.com/cover.jpg"/>'),
  Map: media('Show a location with MapKit.', '<ui:map latitude="40.7532" longitude="-73.9822"/>', 'ios'),
  Video: media('Play a bundled MP4.', '<ui:video source="sample.mp4"/>'),
  'Audio playback': media('Play a bundled WAV.', '<ui:audio source="sample.wav"/>'),
  'Camera capture': selection('Capture a local preview with the system camera.', '<ui:camera name="cover" label="Take photo"/>', 'android'),
  'Platform-specific markup': { ...core, ...club, detail: 'Include a style or control on just one platform.', href: '/reference#platform-specific-hxml',
    hxml: styled('platform="ios" flexDirection="row"', `
    <select-single name="rsvp" style="demo">
      <option value="yes"><text>Going</text></option>
      <option value="no"><text>Can’t go</text></option>
    </select-single>
  `) },
  'Platform request header': { ios: 'Runtime', android: 'Runtime', detail: 'The runtime sends Bracket-Platform automatically. Read it on the server to choose a template.', href: '/reference/go-and-templ',
    hxml: '<text action="navigate" href="/books">Load books for this device</text>' },
  'Accessibility labels': { ...core, limited: true, detail: 'Interactive images use their ID as the label.', example: 'reading', hxml: cover },
  'Reduced motion': interactions('Respect Reduce Motion for child transitions.', `<ui:motion><text action="toggle" target="note">Note</text>${hidden}</ui:motion>`, 'ios'),
  Gestures: interactions('Tap, double-tap, hold or swipe horizontally.', `<ui:gesture trigger="double-tap">${toggle}<text>Double-tap</text></ui:gesture>${hidden}`),
  'Accessibility focus': interactions('Move assistive focus to child content.', '<ui:accessibility-focus label="Focus title"><text>Kindred</text></ui:accessibility-focus>', 'ios'),
  Haptics: interactions('Request tactile feedback on tap.', '<ui:haptic label="Page turn"/>'),
  Clipboard: interactions('Copy text on tap.', '<ui:copy label="Copy" value="Kindred"/>'),
  'Keyboard shortcuts': { ...interactions('Android requires button focus.', `<ui:shortcut label="Note" key="n" modifiers="command">${toggle}</ui:shortcut>${hidden}`), limited: true },
  'Focus management': interactions('Focus a text field from a button.', '<ui:focus label="Write" name="note"/>'),
  'Screen reader announcements': interactions('Announce a message on tap.', '<ui:announce label="Announce" message="Ready"/>'),
  'Drag and drop': interactions('Drag a string to its matching target.', '<ui:drag-drop value="Kindred"><text>Drag Kindred</text></ui:drag-drop>', 'ios'),
  'Device orientation': interactions('Show children in portrait or landscape.', '<ui:orientation preferred="portrait"><text>Portrait</text></ui:orientation>'),
  'Text scaling': { ...layout, detail: 'Font roles follow native type settings.', hxml: styled('fontRole="headline"', note) },
}
