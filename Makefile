SHELL := /bin/zsh

# Xcode 27 on this machine ships the simulator UI as DeviceHub. Override
# DEVELOPER_DIR if your Xcode lives somewhere else.
DEVELOPER_DIR ?= /Applications/Xcode.app/Contents/Developer
export DEVELOPER_DIR

PROJECT       := Campus.xcodeproj
SCHEME        := Campus
SIMULATOR     ?= iPhone 17 Pro
SIMULATOR_OS  ?= latest
DESTINATION   := platform=iOS Simulator,name=$(SIMULATOR),OS=$(SIMULATOR_OS)
DERIVED_DATA  := .build/DerivedData
BUNDLE_ID     := com.example.campus
APP           := $(DERIVED_DATA)/Build/Products/Debug-iphonesimulator/Campus.app
XCODE_ROOT    := $(abspath $(DEVELOPER_DIR)/../..)

.DEFAULT_GOAL := help
.PHONY: help generate build test test-portalkit test-app run run-demo boot-simulator clean distclean

help:
	@printf 'Campus — native IUST portal client\n\n'
	@printf '  make generate      Generate Campus.xcodeproj from project.yml\n'
	@printf '  make build         Build for the simulator destination\n'
	@printf '  make test          Run PortalKit tests and the app UI tests\n'
	@printf '  make test-portalkit  Run only the PortalKit parser/session tests\n'
	@printf '  make run           Build, boot, install, and launch the app\n'
	@printf '  make run-demo      Launch with fictional demo data\n'
	@printf '  make clean         Clean Xcode and SwiftPM build products\n'
	@printf '  make distclean     Remove generated project and build directories\n\n'
	@printf 'Variables: SIMULATOR=%s SIMULATOR_OS=%s\n' '$(SIMULATOR)' '$(SIMULATOR_OS)'

generate:
	xcodegen generate --spec project.yml

build: generate
	xcodebuild \
		-project "$(PROJECT)" \
		-scheme "$(SCHEME)" \
		-destination '$(DESTINATION)' \
		-derivedDataPath "$(DERIVED_DATA)" \
		build

test-portalkit:
	cd PortalKit && swift test

test-app: generate
	xcodebuild \
		-project "$(PROJECT)" \
		-scheme "$(SCHEME)" \
		-destination '$(DESTINATION)' \
		-derivedDataPath "$(DERIVED_DATA)" \
		-parallel-testing-enabled NO \
		test

test: test-portalkit test-app

boot-simulator:
	@xcrun simctl boot "$(SIMULATOR)" >/dev/null 2>&1 || true
	@xcrun simctl bootstatus "$(SIMULATOR)" -b

run: build boot-simulator
	@xcrun simctl terminate "$(SIMULATOR)" "$(BUNDLE_ID)" >/dev/null 2>&1 || true
	@xcrun simctl install "$(SIMULATOR)" "$(APP)"
	@xcrun simctl launch "$(SIMULATOR)" "$(BUNDLE_ID)"
	@open -a Simulator >/dev/null 2>&1 || \
		open "$(XCODE_ROOT)/Contents/Applications/DeviceHub.app" >/dev/null 2>&1 || true

run-demo: build boot-simulator
	@xcrun simctl terminate "$(SIMULATOR)" "$(BUNDLE_ID)" >/dev/null 2>&1 || true
	@xcrun simctl install "$(SIMULATOR)" "$(APP)"
	@xcrun simctl launch "$(SIMULATOR)" "$(BUNDLE_ID)" -demo
	@open -a Simulator >/dev/null 2>&1 || \
		open "$(XCODE_ROOT)/Contents/Applications/DeviceHub.app" >/dev/null 2>&1 || true

clean:
	@xcodebuild -project "$(PROJECT)" -scheme "$(SCHEME)" clean >/dev/null 2>&1 || true
	@rm -rf "$(DERIVED_DATA)"
	@cd PortalKit && swift package clean

distclean: clean
	@rm -rf "$(PROJECT)" PortalKit/.build
