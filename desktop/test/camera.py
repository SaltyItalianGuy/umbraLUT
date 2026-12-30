# Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""A pretend a7 for the installer. It never looks at real devices: install.contexts is replaced before anything runs.

Usage: python camera.py app.apk package     How it behaves comes from ALDER_CAMERA:
good, none, several, model, unknown, unsupported, noswitch, refused, unplugged, silent, installmode
With ALDER_CARD it writes down which files are on that pretend card at the moment it is switched over, into ALDER_CARD_LIST.
It answers the same USB commands as the camera, opens a real TLS 1.0 connection as Android 2.3 does, and unpacks the app.
"""
import hashlib, json, os, struct, sys, threading, time, warnings
if os.environ.get('ALDER_SSL'):  # the installer's own Python has no ssl, only this pretend camera needs it
 sys.path.append(os.environ['ALDER_SSL'])
 os.add_dll_directory(os.environ['ALDER_SSL'])
import ssl
if os.environ.get('ALDER_SSL'):  # or it would hide a file that is missing in the installer, as happened with pyexpat
 sys.path.remove(os.environ['ALDER_SSL'])
warnings.simplefilter('ignore', DeprecationWarning)
sys.path.insert(0, os.environ.get('ALDER_INSTALLER') or os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'installer'))
import install
from pmca import spk
from pmca.usb.driver import *
from pmca.usb.sony import *

mode = os.environ.get('ALDER_CAMERA', 'good')
slow = float(os.environ.get('ALDER_CAMERA_SLOW', '0'))
A, D = SonyAppInstallCamera, SonyMtpAppInstallDevice
common = lambda sub, data: A.CommonMsgHeader.pack(version=1, type=sub, size=A.CommonMsgHeader.size + len(data)) + data


class A7:
 def __init__(self):
  self.mode, self.ready, self.out, self.version = 'app' if mode == 'installmode' else 'msc', 0, [], '0.9'
  self.lock = threading.Lock()  # OpenSSL's memory buffers cannot take a write during a read

 def tell(self, kind, data):
  self.out.append(D.MsgHeader.pack(type=kind) + data)

 def rest(self, url, body):
  data = b'POST ' + url + b' REST/1.0\r\nContent-type: application/json\r\n\r\n' + json.dumps(body).encode()
  self.tell(A.SONY_MSG_Rest, A.RestMsgHeader.pack(type=A.SONY_MSG_Rest_In, size=len(data)) + data)

 def hear(self, data):
  kind, data = D.MsgHeader.unpack(data).type, data[D.MsgHeader.size:]
  if kind == A.SONY_MSG_Common:
   if A.CommonMsgHeader.unpack(data).type == A.SONY_MSG_Common_Start:
    self.tell(kind, common(A.SONY_MSG_Common_Hello, A.ProtocolMsgHeader.pack(numProtocols=0)))
  elif kind == A.SONY_MSG_Rest:
   assert b'TCD = https://www.playmemoriescameraapps.com/' in data
   answer = b'REST/1.0 200 OK\r\nContent-type: application/json\r\n\r\n{"resultCode": 0, "message": "ok"}'
   self.tell(kind, A.RestMsgHeader.pack(type=A.SONY_MSG_Rest_Out, size=len(answer)) + answer)
   if mode != 'silent':
    threading.Thread(target=self.work, daemon=True).start()
  elif kind == A.SONY_MSG_Tcp and A.CommonMsgHeader.unpack(data).type == A.SONY_MSG_Tcp_ProxyData:
   data = data[A.CommonMsgHeader.size + A.TcpMsgHeader.size:]
   with self.lock:
    self.incoming.write(data[A.SslDataMsgHeader.size:])

 # The camera's side of the connection, sent through USB messages.
 def connect(self, n):
  self.incoming, self.outgoing, self.n = ssl.MemoryBIO(), ssl.MemoryBIO(), n
  host = b'www.playmemoriescameraapps.com'
  self.tell(A.SONY_MSG_Tcp, common(A.SONY_MSG_Tcp_ProxyConnect, A.TcpMsgHeader.pack(socketFd=n) + A.ProxyConnectMsgHeader.pack(port=443, hostSize=len(host)) + host))
  c = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
  c.check_hostname, c.verify_mode = False, ssl.CERT_NONE
  c.minimum_version = c.maximum_version = ssl.TLSVersion.TLSv1
  c.set_ciphers('AES128-SHA:@SECLEVEL=0')
  self.tls = c.wrap_bio(self.incoming, self.outgoing)
  self.does(self.tls.do_handshake)

 def flush(self):
  data = self.outgoing.read()
  while data:
   part, data = data[:8000], data[8000:]
   self.tell(A.SONY_MSG_Tcp, common(A.SONY_MSG_Tcp_ProxyData, A.TcpMsgHeader.pack(socketFd=self.n) + A.SslDataMsgHeader.pack(size=len(part)) + part))

 def does(self, f):
  while True:
   try:
    with self.lock:
     r = f()
    self.flush()
    return r
   except ssl.SSLWantReadError:
    self.flush()
    time.sleep(.001)

 def ask(self, n, head, body=b'', progress=None):
  self.connect(n)
  self.does(lambda: self.tls.write(head + b'Host: www.playmemoriescameraapps.com\r\nContent-Length: %d\r\n\r\n' % len(body) + body))
  data = b''
  while b'\r\n\r\n' not in data:
   data += self.does(lambda: self.tls.read(65536))
  head, data = data.split(b'\r\n\r\n', 1)
  size = int([l.split(b':')[1] for l in head.split(b'\r\n') if l.lower().startswith(b'content-length')][0])
  parts, have = [data], len(data)
  while have < size:
   parts.append(self.does(lambda: self.tls.read(65536)))
   have += len(parts[-1])
   if progress:
    progress(have, size)
  self.tell(A.SONY_MSG_Tcp, common(A.SONY_MSG_Tcp_ProxyDisconnect, A.TcpMsgHeader.pack(socketFd=n)))
  time.sleep(.05)
  return b''.join(parts)

 def report(self, n):
  body = json.dumps({'deviceinfo': {'name': 'ILCE-7', 'battery': '80'}, 'applications': [{'name': 'com.example.other', 'version': '1.00'}] + ([{'name': sys.argv[2], 'version': self.version}] if self.version else [])}).encode()
  return json.loads(self.ask(n, b'POST / HTTP/1.1\r\n', body))['actions']

 def work(self):
  action, = self.report(1)
  assert action['command'] == 'dlandinstall', action
  shown = [-1]
  def progress(have, size):
   p = have * 80 // size
   if p >= shown[0] + 5:
    shown[0] = p
    self.rest(b'/task/progress', {'status': 1, 'status text': 'Downloading', 'percent': p, 'total size': size})
    time.sleep(slow / 16)
   if mode == 'unplugged' and p > 40:
    self.mode = 'gone'
    time.sleep(99)
  app = spk.parse(self.ask(2, b'GET / HTTP/1.1\r\n', progress=progress))
  with open(sys.argv[1], 'rb') as f:
   assert hashlib.sha256(app).digest() == hashlib.sha256(f.read()).digest(), 'the app did not arrive whole'
  if mode == 'refused':
   self.rest(b'/task/complete', {'resultCode': 201, 'message': 'Error completed'})
   return
  time.sleep(slow / 4)
  self.version = os.environ.get('ALDER_CAMERA_NOW', '0.10')
  assert self.report(3) == []
  self.rest(b'/task/progress', {'status': 2, 'status text': 'Done', 'percent': 100, 'total size': len(app)})
  self.rest(b'/task/complete', {'resultCode': 0, 'message': 'Completed'})


camera = A7()


class Msc(BaseMscDriver):
 asked = False

 def sendCommand(self, command):
  return MSC_SENSE_OK

 def sendReadCommand(self, command, size):
  if command[0] == 0x7a:
   assert self.asked and command[1] == 1
   plist, name = b'p' * 525, b'ILCE-6000' if mode == 'model' else b'ILCE-7'
   body = struct.pack('<I', len(plist)) + plist + bytes(4) + bytes([len(name)]) + name + b'CODE!NUMB'
   return MSC_SENSE_OK, (struct.pack('<IHH8x', len(body), 1, 0) + body).ljust(size, b'\0')
  assert command[0] == 0x12, 'only an inquiry may be read'
  return MSC_SENSE_OK, (b'\0\x80\0\1\x1f\0\0\0' + b'Sony    ' + b'DSC             ' + b'1.00').ljust(size, b'\0')[:size]

 def sendWriteCommand(self, command, data):
  size, cmd, _ = struct.unpack('<IHH', data[:8])
  if command[0] == 0x7a and struct.unpack('<I', command[1:5])[0] == 1 and cmd == 1:  # which model it is
   self.asked = True
   return (5, 0x24, 0) if mode == 'unknown' else MSC_SENSE_OK
  assert self.asked, 'the model must be asked first'
  assert (command[0], struct.unpack('<I', command[1:5])[0], cmd) == (0x7a, 5, 2), 'only the switch to app installation may be sent'
  if mode == 'unsupported':
   return (5, 0x20, 0)
  if os.environ.get('ALDER_CARD'):
   with open(os.environ['ALDER_CARD_LIST'], 'w') as f:
    f.write('\n'.join(sorted(os.path.relpath(os.path.join(d, n), os.environ['ALDER_CARD']) for d, _, ns in os.walk(os.environ['ALDER_CARD']) for n in ns)))
  camera.mode = 'gone'
  if mode != 'noswitch':
   threading.Timer(1, lambda: setattr(camera, 'mode', 'app')).start()
  return MSC_SENSE_OK


class Mtp(BaseMtpDriver):
 def alive(self):
  if camera.mode != 'app':
   raise OSError('device removed')

 def sendCommand(self, code, args):
  self.alive()
  return 0x2001

 def sendReadCommand(self, code, args):
  self.alive()
  if code == 0x1001:
   text = lambda s: bytes([len(s) + 1]) + (s + '\0').encode('utf-16-le') if s else b'\0'
   ints = lambda v: struct.pack('<I%dH' % len(v), len(v), *v)
   return 0x2001, b'\0' * 8 + text('sony.net/SEN_PRXY_MSG:1.0;') + b'\0\0' + ints([0x9488, 0x9489, 0x948c, 0x948d]) + ints([]) * 4 + text('Sony Corporation') + text('ILCE-7') + text('1') + text('0')
  if code == D.PTP_OC_GetProxyMessageInfo:
   self.next = camera.out.pop(0) if camera.out else b''
   return 0x2001, D.InfoMsgHeader.pack(magic=D.InfoMsgHeaderMagic, dataSize=len(self.next))
  assert code == D.PTP_OC_GetProxyMessage
  return (0x2001, self.next) if self.next else (D.PTP_RC_NoData, b'')

 def sendWriteCommand(self, code, args, data):
  self.alive()
  if code == D.PTP_OC_SendProxyMessage:
   camera.hear(data)
  return 0x2001


class Usb(BaseUsbContext):
 def listDevices(self, vendor):
  here = camera.mode == ('msc' if self.classType == USB_CLASS_MSC else 'app') and mode != 'none'
  return [UsbDeviceHandle('pretend', vendor, 0x7c0)] * (2 if mode == 'several' else 1) if here else []

 def openDevice(self, device):
  return Msc() if self.classType == USB_CLASS_MSC else Mtp()


install.contexts = lambda: [Usb('pretend card', USB_CLASS_MSC), Usb('pretend install mode', USB_CLASS_PTP)]
install.SWITCH, install.SILENT = 4, 6
if __name__ == '__main__':
 install.run()
