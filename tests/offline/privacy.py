"""Compare the packaged flags, not just the build script's source."""
from pathlib import Path
from zipfile import ZipFile
import sys
assert 2<=len(sys.argv)<=3,"usage: privacy.py normal.apk [diagnostic.apk]"
for idx,path in enumerate(sys.argv[1:]):
 with ZipFile(path) as z:
  dex=z.read("classes.dex")
  for token in [b"set_city",b"force_intro",b"preview src="]:
   assert (token in dex)==bool(idx),(path,token)
  for token in [b"APP %s | %s |",b"loaded: dock=",b"http://ip-api", b"global key:", b"boot window: ", b"retry (current=",b"sfx focus", b"sfx dismiss",b"sfx select"]:
   assert token not in dex,(path,token)
  for token in [b"boot_intro",b"sound_enabled",b"weather_enabled",b"https://ipwho.is/",b"https://api.open-meteo.com"]:
   assert token in dex,(path,token)
  print("PASS packaged diagnostic markers, weather protocols, sound and boot controls:",Path(path).name)
