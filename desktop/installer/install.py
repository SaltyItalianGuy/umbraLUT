# Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Installs one APK on a Sony camera, with the install code of ma1co's Sony-PMCA-RE (folder pmca).

Usage: python install.py app.apk package
This acts on whatever camera is connected. For tests use test/camera.py, which has a pretend camera.
Prints one line of JSON per event: {"step": ...}, {"percent": n}, {"had": version}, then {"done": version} or {"error": code, "detail": ...}.
"""
import json, os, sys, threading, time
from pmca import installer
from pmca.marketserver.server import LocalMarketServer
from pmca.usb import InvalidCommandException, MscDevice, MtpDevice
from pmca.usb.driver import USB_CLASS_MSC
from pmca.usb.sony import *

here = os.path.dirname(os.path.abspath(__file__))
MODEL = 'ILCE-7'  # umbraLUT works with this camera's memory directly and could freeze another one
SWITCH, SILENT = 60, 180  # seconds: Windows may set up the camera's install mode the first time; the camera is quiet while it installs


class Stop(Exception):
 def __init__(self, code, detail=''):
  super().__init__(detail)
  self.code = code


def say(**what):
 sys.stdout.write(json.dumps(what) + '\n')
 sys.stdout.flush()


def contexts():
 from pmca.usb.driver.windows.msc import MscContext
 from pmca.usb.driver.windows.wpd import MtpContext
 return [MscContext(), MtpContext()]


def look(drivers, problems):
 """All Sony cameras now connected. A device that cannot be asked is noted and left alone."""
 found = []
 for d in drivers:
  for handle in list(d.listDevices(SONY_ID_VENDOR)):
   try:
    if isSonyMscUpdaterCamera(handle):
     continue
    drv = d.openDevice(handle)
    if d.classType == USB_CLASS_MSC:
     if isSonyMscCamera(MscDevice(drv).getDeviceInfo()):
      found.append(SonyMscExtCmdDevice(drv))
    else:
     info = MtpDevice(drv).getDeviceInfo()
     if isSonyMtpAppInstallCamera(info):
      found.append(SonyMtpAppInstallDevice(drv))
     elif isSonyMtpCamera(info):
      found.append(SonyMtpExtCmdDevice(drv))
   except Exception as e:
    problems.append('%s: %s' % (type(e).__name__, e))
 return found


class Server(LocalMarketServer):
 """Hands out this one APK, and keeps what the camera says about itself before and after."""
 def __init__(self, package, *a, **k):
  super().__init__(*a, **k)
  self.package, self.reports, self.served, self.trouble = package, [], False, ''

 def version(self, report):
  for a in report.get('applications') or []:
   if a.get('name') == self.package:
    return str(a.get('version') or '')

 def handlePost(self, handler, body):
  super().handlePost(handler, body)
  self.reports.append(self.result)
  if len(self.reports) == 1:
   say(had=self.version(self.result) or '')

 def handleGet(self, handler):
  self.served = True
  super().handleGet(handler)

 def handle_error(self, request, address):
  self.trouble = repr(sys.exc_info()[1])


class Camera(SonyAppInstallCamera):
 heard = 0

 def receive(self):
  message = super().receive()
  if message is not None:
   Camera.heard = time.monotonic()
  return message


def watch():
 """Ends this program when the camera says nothing for a long time, because the loops below would wait forever."""
 Camera.heard = time.monotonic()
 def run():
  while time.monotonic() - Camera.heard < SILENT:
   time.sleep(.2)
  say(error='silent', detail='')
  os._exit(1)
 threading.Thread(target=run, daemon=True).start()


def check(device):
 """Stops with any camera but the one the app is made for."""
 try:
  model = device.getDeviceInfo().model if isinstance(device, MtpDevice) else SonyExtCmdCamera(device).getModelName()
 except Exception as e:
  raise Stop('unknown', '%s: %s' % (type(e).__name__, e))
 if model.strip(' \0') != MODEL:
  raise Stop('model', model)
 say(model=MODEL)


def switched(drivers):
 """Finds the one camera and brings it into its install mode."""
 problems = []
 found = look(drivers, problems)
 if len(found) > 1:
  raise Stop('several')
 if not found:
  raise Stop('busy' if problems else 'none', '; '.join(problems))
 check(found[0])
 if isinstance(found[0], SonyAppInstallDevice):
  return found[0]
 say(step='switching')
 try:
  SonyExtCmdCamera(found[0]).switchToAppInstaller()
 except InvalidCommandException as e:
  raise Stop('unsupported', str(e))
 del found
 end = time.monotonic() + SWITCH
 while time.monotonic() < end:
  time.sleep(.5)
  problems = []
  try:
   now = look(drivers, problems)
  except Exception as e:
   problems.append(str(e))
   continue
  if len(now) == 1 and isinstance(now[0], SonyAppInstallDevice):
   return now[0]
 raise Stop('switch', '; '.join(problems))


def main(path, package):
 with open(path, 'rb') as f:
  apk = f.read()
 drivers = contexts()
 for d in drivers:
  d.__enter__()
 say(step='looking')
 watch()
 device = switched(drivers)
 Camera.heard = time.monotonic()
 # Any free port: only this program uses it, passing on what the camera sends.
 server = Server(package, os.path.join(here, 'certs', 'localtest.me.pem'), port=0)
 # Never shut down in an orderly way: that would wait for a camera that is gone. The program ends right after this.
 server.startup()
 server.setApk(apk)
 say(step='copying')
 last = [None]
 def status(s):
  if s.percent != last[0]:
   last[0] = s.percent
   say(percent=s.percent, text=s.message)
 try:
  result = installer.install(Camera(device), *server.server_address, server.getXpd(), status)
 except Exception as e:
  raise Stop('lost', '%s: %s %s' % (type(e).__name__, e, server.trouble))
 if result.code != 0:
  raise Stop('refused', '%s %s' % (result.code, result.message))
 if not server.served:
  raise Stop('refused', 'the camera never asked for the app')
 now = server.version(server.reports[-1]) if len(server.reports) > 1 else None
 say(done=now or '')


def run():
 try:
  main(*sys.argv[1:3])
 except Stop as e:
  say(error=e.code, detail=str(e))
  os._exit(1)
 except Exception as e:
  say(error='other', detail='%s: %s' % (type(e).__name__, e))
  os._exit(1)
 os._exit(0)


if __name__ == '__main__':
 run()
