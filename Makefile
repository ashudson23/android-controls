JAVA_HOME ?= /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export JAVA_HOME

APP_ID := com.anthony.androidcontrols
MAIN_ACTIVITY := $(APP_ID)/.MainActivity
APK_DEBUG := app/build/outputs/apk/debug/app-debug.apk
ADB := adb $(if $(DEVICE),-s $(DEVICE))

.PHONY: help devices test build release check androidtest install launch deploy logs uninstall clean

##@ general

help: ## this help
	@awk 'BEGIN {FS = ":.*##"} \
	/^##@/ {printf "\n%s\n", substr($$0, 5)} \
	/^[a-zA-Z0-9_-]+:.*##/ {printf " %-12s -%s\n", $$1, $$2}' $(MAKEFILE_LIST)
	@printf "\n"

devices: ## list connected adb devices
	$(ADB) devices -l

##@ build & test

test: ## run JVM unit tests
	./gradlew testDebugUnitTest

build: ## build debug APK
	./gradlew assembleDebug

release: ## build release APK
	./gradlew assembleRelease

check: ## run lint, unit tests, and debug build
	./gradlew lintDebug testDebugUnitTest assembleDebug

androidtest: ## run instrumented tests on connected device
	./gradlew connectedDebugAndroidTest

##@ deploy & debug

install: build ## build and install debug APK to tablet
	$(ADB) install -r $(APK_DEBUG)

launch: ## launch app on tablet
	$(ADB) shell am start -n $(MAIN_ACTIVITY)

deploy: install launch ## build, install, and launch on tablet

logs: ## stream app and crash logs from tablet
	$(ADB) logcat -v time AndroidRuntime:E System.err:W *:S

uninstall: ## uninstall app from tablet
	$(ADB) uninstall $(APP_ID)

##@ clean up

clean: ## clean gradle build outputs
	./gradlew clean
