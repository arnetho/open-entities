#!/usr/bin/env python3
"""Testet das Plugin gegen das SDK, ohne Gerät: Logik, Manifest."""
import os
import subprocess
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from android_sdk import android_platform
import plugin_manifest

root = Path(__file__).resolve().parents[1]
java_home = os.environ.get('JAVA_HOME')


def tool(name):
    return str(Path(java_home) / 'bin' / name) if java_home else name


# Die Overlay-Klassen des SDK nutzen Android-Views. Die Tests zeichnen nie eine View,
# die Stub-Klassen der Plattform reichen daher zum Kompilieren und Laden.
sdk_root = Path(os.environ.get('ANDROID_HOME', os.environ.get('ANDROID_SDK_ROOT', str(Path.home() / 'android-sdk'))))
try:
    platform = str(android_platform(sdk_root))
except ValueError as error:
    raise SystemExit(str(error)) from error

sources = [*sorted((root / 'sdk/src').rglob('*.java')), *sorted((root / 'src').rglob('*.java')),
           *sorted((root / 'tests').rglob('*.java'))]
with tempfile.TemporaryDirectory(prefix='kiosk-plugin-test-') as directory:
    subprocess.run([tool('javac'), '-encoding', 'UTF-8', '--release', '8', '-cp', platform,
                    '-d', directory, *map(str, sources)], check=True)
    subprocess.run([tool('java'), '-Dfile.encoding=UTF-8', '-ea', '-cp', os.pathsep.join([directory, platform]),
                    'de.kiosk.openentities.OpenEntitiesTest'], check=True, cwd=root)

# Das Manifest muss die Prüfung des Builders bestehen.
plugin_manifest.build_manifest(root / 'kiosk-satellite-plugin.json', None)
print('Manifest ok')
