.PHONY: run docs docs-build docs-preview generate android install publish-android release-prepare release-check

PORT ?= 4331
API_PORT ?= 4332
PREVIEW_PORT ?= 4333
export BASE_PATH

publish-android:
	mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android publishAllPublicationsToBracketRepository

release-prepare:
	python3 scripts/release.py $(VERSION)

release-check:
	python3 scripts/release.py --check --base "$(or $(BASE_SHA),origin/master)"

docs/node_modules/.installed: docs/package.json docs/package-lock.json $(wildcard docs/vendor/*.tgz)
	npm --prefix docs ci
	touch $@

docs: docs/node_modules/.installed
	go build -ldflags "-X main.basePath=$(BASE_PATH)" -o .bin/api ./site
	@set -e; \
	.bin/api -addr :$(API_PORT) & api=$$!; \
	trap 'kill $$api 2>/dev/null || true' EXIT; \
	API_PORT=$(API_PORT) npm --prefix docs run dev -- --ignore-lock --port $(PORT)

docs-build: docs/node_modules/.installed
	npm --prefix docs run build -- --ignore-lock
	go run ./site/stage
	CGO_ENABLED=0 go build -tags embedded -trimpath -ldflags "-X main.basePath=$(BASE_PATH)" -o .bin/docs ./site

docs-preview: docs-build
	.bin/docs -addr :$(PREVIEW_PORT)

generate:
	mise x aqua:a-h/templ@v0.3.1100 -- templ generate

run:
	go run .

android:
	mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android assembleDebug

install: android
	mise x android-sdk@22.0 -- adb -e install -r android/build/outputs/apk/debug/Bracket-debug.apk
	mise x android-sdk@22.0 -- adb -e shell am start -n demo.hypermedia/.MainActivity
