---
title: Media
sidebar:
  order: 19
---

Enable [device controls](/plugins/controls#device-controls) to play media or show maps. Pass the allowed image hosts when registering the group:

```swift
registry.installDeviceControls(allowedImageHosts: ["images.example.com"])
```

```kotlin
registry.installDeviceControls(allowedImageHosts = setOf("images.example.com"))
```

## Bundled playback

`<ui:video source="sample.mp4"/>` and `<ui:audio source="sample.wav"/>` play bundled assets. Omit `source` to use those defaults. Only safe `.mp4` video and `.wav` audio basenames are accepted. Playback starts only after a user action; players are released when removed. Android assets belong in the app's `assets` directory.

## Map

`<ui:map latitude="40.7532" longitude="-73.9822"/>` shows a MapKit map on iOS. Latitude must be -90–90 and longitude -180–180. Invalid coordinates show an unavailable message. Android does not register this element.

## Remote image

`<ui:remote-image source="https://images.example.com/cover.jpg"/>` loads only HTTPS URLs whose exact lowercase host is in `allowedImageHosts`. URLs with credentials, explicit ports, and redirects are rejected. Cookies are disabled; on Android, loading also stops if a process-wide cookie handler is configured. The streamed response is limited to 5 MB and decoded dimensions to 4096 × 4096 pixels. Android hosts need the `INTERNET` permission.
