---
title: Selection
sidebar:
  order: 21
---

Enable [device controls](/plugins/controls#device-controls) to add native file and photo pickers. Each opens only after a tap.

```xml
<screen xmlns="https://hyperview.org/hyperview" xmlns:ui="urn:bracket:controls">
  <body><form id="selection">
    <ui:file-picker name="document" label="Choose document"/>
    <ui:photo-picker name="cover" label="Choose photo"/>
    <ui:camera platform="android" name="capture" label="Take photo"/>
  </form></body>
</screen>
```

Selection updates the named field with the display filename or a status such as `Photo selected`. Photos show a local thumbnail. File contents are not placed in HXML or uploaded.

Use `<ui:camera platform="android">` for camera capture. Android opens the system camera preview and returns a small in-memory image; it does not save a full-resolution photo. No camera permission is requested. Missing camera support or preview access is reported in place.

Picker cancellation leaves the draft unchanged. Missing file names use a generic label, and unavailable previews or pickers show a brief message.
