---
title: Selection
sidebar:
  order: 21
---

Enable [device controls](/plugins/controls#device-controls) to add native file and photo pickers. Each opens only after a tap.

```xml
<screen xmlns="https://hyperview.org/hyperview" xmlns:ui="urn:bracket:controls">
  <body><form id="selection">
    <ui:file-picker name="document" label="Choose document"
      accept="image/*,application/pdf" upload="/files/upload" max-size="10485760"/>
    <ui:photo-picker name="cover" label="Choose photo"/>
    <ui:camera platform="android" name="capture" label="Take photo"/>
    <ui:share href="/files/latest" label="Share file"/>
  </form></body>
</screen>
```

`ui:file-picker` keeps the selected filename in the named field. With `upload`, it posts the file as multipart field `file` after the user chooses it. `accept` uses comma-separated MIME types and `max-size` is bytes (10 MiB maximum). Keep uploads same-origin; the runtime sends its authenticated cookies and host request headers, including CSRF headers. A `303` to a same-origin HXML file list replaces the current runtime screen without dismissing a presented runtime. A `200` HXML fragment can replace the element named by `target`, for example `target="feedback"`.

Use `<ui:share href="/files/latest" label="Share file"/>` to download and share a same-origin file using the host’s authenticated request headers. Transfers are limited to 10 MiB. File contents are never put in HXML or logged.

Use `<ui:camera platform="android">` for camera capture. Android opens the system camera preview and returns a small in-memory image; it does not save a full-resolution photo. No camera permission is requested. Missing camera support or preview access is reported in place.

Picker cancellation leaves the draft unchanged. Missing file names use a generic label, and unavailable previews or pickers show a brief message.
