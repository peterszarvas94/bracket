import type { Coverage } from './catalog'

const core = { ios: 'Core', android: 'Core' } as const
const club = { example: 'book-club' } as const
const controls = { ...club, ios: 'Controls', android: 'Controls', href: '/plugins/controls' } as const
const kyoto = { ios: 'Host', android: 'Host', example: 'kyoto' } as const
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

export const coverage: Record<string, Coverage> = {
  Button: { ...core, detail: 'Give text a press action.', href: forms,
    hxml: '<view><text action="toggle" target="note">Notes</text><text id="note" hide="true">Chapter 3</text></view>' },
  'Image button': { ...core, detail: 'Press a cover to reveal its year.', example: 'reading',
    hxml: styled('width="80" height="112"', '<image id="Solaris" style="demo" source="./covers/solaris.png" action="toggle" target="year"/><text id="year" hide="true">1961</text>') },
  'Toggle button': { ios: 'Example', android: 'Example', detail: 'The reader:favorite field toggles a heart.', example: 'reading' },
  Switch: { ...core, ...club, detail: 'Sends on or off.', hxml: '<switch name="bring"/>' },
  'Checkbox group': { ios: 'None', android: 'Core', ...club, detail: 'Multiple choices. iOS uses toggle buttons instead.',
    hxml: '<select-multiple name="topic"><option value="Story"><text>Story</text></option><option value="Cast"><text>Cast</text></option></select-multiple>' },
  'Radio button': { ios: 'None', android: 'Core', ...club, detail: 'Single choice. iOS uses toggles or a segmented picker.',
    hxml: '<select-single name="format"><option value="print"><text>Print</text></option><option value="audio"><text>Audio</text></option></select-single>' },
  'Dropdown picker': { ...core, detail: 'Choose a labeled value.',
    hxml: '<picker-field name="format" value="print"><picker-item value="print" label="Print"/><picker-item value="audio" label="Audio"/></picker-field>' },
  'Segmented control': { ios: 'Core', android: 'None', ...club, detail: 'Simple horizontal choices use segments on iOS. Android shows radio buttons.',
    hxml: styled(row, '<select-single name="format" style="demo"><option value="print"><text>Print</text></option><option value="audio"><text>Audio</text></option></select-single>') },
  Slider: { ios: 'Example', android: 'Example', detail: 'The reader:progress field sets a page number.', example: 'reading' },

  Form: { ...core, ...club, detail: 'Collects named fields. Runtime submits them.', href: forms,
    hxml: '<form id="edit"><text-field name="title"/></form>' },
  'Text field': { ...core, detail: 'Single-line input.', hxml: '<text-field name="title" placeholder="Title"/>' },
  'Multiline text': { ...core, detail: 'Accepts line breaks.', example: 'reading', hxml: '<text-field name="note" multiline="true"/>' },
  Password: { ...core, detail: 'Masks a single line of text.', hxml: '<text-field name="password" secure="true"/>' },
  'Email field': { ...core, limited: true, detail: 'Email keyboard only. Validate in the app.',
    hxml: '<text-field name="email" keyboard-type="email-address"/>' },
  'Date picker': { ios: 'Example', android: 'Example', ...club, detail: 'The fields:date plugin selects the meeting day.', href: '/plugins/custom-plugins' },
  'Field error': { ios: 'Runtime', android: 'Runtime', ...club, limited: true, detail: 'Return a form fragment with error text beside the field.', href: `${forms}#submit-and-replace-a-form` },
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
  Snackbar: { ios: 'None', android: 'Internal', detail: 'Android shows recovery actions in a snackbar.', href: '/reference/recovery' },
  Disclosure: { ...core, limited: true, detail: 'Toggle visibility by ID. No expansion semantics.', href: forms,
    hxml: '<view><text action="toggle" target="details">Details</text><text id="details" hide="true">More information</text></view>' },
  'Vertical scroller': { ios: 'Host', android: 'Host', detail: 'RemoteScreen or the app scrolls the screen.' },
  Scrollbar: { ios: 'Host', android: 'None', detail: 'SwiftUI scroll views provide indicators.' },

  List: { ...core, detail: 'Use stable keys for list rows.', example: 'reading', hxml: '<list><item key="a"><text>Item</text></item></list>' },
  'Sectioned list': { ...core, detail: 'Interleave headings and keyed items.', example: 'reading',
    hxml: '<section-list><section-title><text>Today</text></section-title><item key="a"><text>Item</text></item></section-list>' },
  'Sticky heading': { ios: 'None', android: 'None', detail: 'Section titles scroll with the rows.' },
  'Virtualized rows': { ...core, limited: true, detail: 'Plain top-level lists in a scrollable screen.', href: '/reference' },
  Pagination: { ios: 'None', android: 'None', detail: 'Page links replace the whole document.', href: `${forms}#return-to-a-list` },

  'Vertical stack': { ...layout, detail: 'Views stack vertically by default.', hxml: '<view><text>One</text><text>Two</text></view>' },
  'Horizontal stack': { ...layout, detail: 'Set flexDirection to row.', hxml: styled(row, pair) },
  'Flexible spacer': { ...layout, ...club, detail: 'Fills spare width in a row. Elsewhere reserves its minimum height.',
    hxml: styled(row, '<view style="demo"><text>Start</text><spacer min="8"/><text>End</text></view>') },
  Divider: { ...layout, ...club, detail: 'Horizontal hairline.', hxml: '<divider/>' },
  'Spacing and alignment': { ...layout, ...club, detail: 'Set the gap and cross-axis alignment.', hxml: styled(`${row} gap="8" alignItems="center"`, pair) },
  Padding: { ...layout, ...club, detail: 'Horizontal and vertical values override padding.', hxml: styled('padding="8" paddingHorizontal="16"', note) },
  Card: { ...layout, ...club, detail: 'Style a view with padding, a background and rounded corners.',
    hxml: styled('padding="16" backgroundColor="surfaceVariant" cornerRadius="14"', '<view style="demo"><text>Next pick</text><divider/><text>Dune</text></view>') },
  'Safe area': { ios: 'Host', android: 'Host', detail: 'The app handles insets.' },
  'Semantic colors': { ...layout, ...club, detail: 'Use primary, secondary, accent, surface or surfaceVariant.', hxml: styled('color="secondary" backgroundColor="surface"', note) },
  'Rounded corners and borders': { ...layout, ...club, detail: 'Clip content and draw a border.', hxml: styled('cornerRadius="8" borderWidth="1" borderColor="accent" padding="12"', note) },
  Typography: { ...layout, detail: 'Choose a role, size, weight and font family.', hxml: styled('fontRole="title" fontFamily="serif" fontWeight="semibold"', note) },
  'Text alignment and limits': { ...layout, detail: 'Align lines and cap the line count.', hxml: styled('textAlign="end" numberOfLines="2"', note) },
  'Liquid Glass': { ...kyoto, android: 'None', detail: 'Kyoto uses glass controls on iOS 26 and later.' },

  'Link to screen': { ios: 'Runtime', android: 'Runtime', ...club, detail: 'Push a screen or replace the current one.', href: forms,
    hxml: '<text action="push" href="/books/42">Book</text>' },
  Back: { ios: 'Runtime', android: 'Runtime', detail: 'Pop, then reload remote screens.', href: forms, hxml: '<text action="back">Back</text>' },
  'External link': { ios: 'None', android: 'None', detail: 'Runtime stays on the original origin.' },
  'Top app bar': { ios: 'Host', android: 'Host', detail: 'The app owns the toolbar. HXML header is a stack.' },
  'Bottom navigation': { ...kyoto, detail: 'Switch between Explore, Day plan and Saved.' },
  'Side drawer': { ...kyoto, detail: 'A custom sidebar on iOS and a modal drawer on Android.' },
  'Plain text': { ...core, detail: 'Literal or bound text.', hxml: '<text>Hello</text>' },
  Heading: { ...core, limited: true, detail: 'Section titles have heading semantics.', example: 'reading',
    hxml: '<section-list><section-title><text>Books</text></section-title></section-list>' },
  Image: { ...core, example: 'reading', detail: 'Bundled or inline PNG and JPEG with explicit dimensions.',
    hxml: styled('width="80" height="112"', '<image style="demo" source="./covers/solaris.png"/>') },
  Icon: { ...kyoto, detail: 'The host chooses symbols and vectors.' },
  Badge: { ...kyoto, detail: 'Saved shows a count in the navigation bar.' },
  'Progress bar': { ios: 'None', android: 'Internal', detail: 'Indeterminate loading and saving indicator.' },
  Spinner: { ios: 'Internal', android: 'None', detail: 'Loading, saving or reconnecting.' },
  'Empty state': { ...kyoto, detail: 'Saved shows a message when there are no places.' },
  'Error notice': { ios: 'Internal', android: 'Internal', detail: 'RuntimeNotice shows retry or dismissal actions.', href: '/reference/recovery' },
  'Platform-specific markup': { ...core, ...club, detail: 'Include a style or control on just one platform.', href: '/reference#platform-specific-hxml',
    hxml: styled('platform="ios" flexDirection="row"', `
    <select-single name="rsvp" style="demo">
      <option value="yes"><text>Going</text></option>
      <option value="no"><text>Can’t go</text></option>
    </select-single>
  `) },
  'Platform request header': { ios: 'Runtime', android: 'Runtime', detail: 'Read Bracket-Platform on the server to choose a template.', href: '/reference/go-and-templ' },
  'Accessibility labels': { ...core, limited: true, detail: 'Interactive images use their ID as the label.', example: 'reading' },
  'Reduced motion': { ...kyoto, android: 'None', detail: 'Kyoto adapts its sidebar and list animations on iOS.' },
  Gestures: { ...core, limited: true, detail: 'Press actions only.', href: forms },
  'Text scaling': { ...layout, detail: 'Font roles follow native type settings.', hxml: styled('fontRole="headline"', note) },
}
