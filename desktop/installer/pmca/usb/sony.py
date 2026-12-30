"""Methods to communicate with Sony MTP devices

From ma1co's Sony-PMCA-RE. For Alder Studio the parts for firmware updates, service mode and camera settings were removed."""

import abc
import binascii
from collections import namedtuple, OrderedDict
from datetime import datetime, timedelta
from io import BytesIO

from . import *
from ..util import *

CameraInfo = namedtuple('CameraInfo', 'plist, modelName, modelCode, serial')
LensInfo = namedtuple('LensInfo', 'type, model, region, version')

ResponseMessage = namedtuple('ResponseMessage', 'data')
RequestMessage = namedtuple('RequestMessage', 'data')
InitResponseMessage = namedtuple('InitResponseMessage', 'protocols')
SslStartMessage = namedtuple('SslStartMessage', 'connectionId, host, port')
SslSendDataMessage = namedtuple('SslSendDataMessage', 'connectionId, data')
SslEndMessage = namedtuple('SslEndMessage', 'connectionId')

SONY_ID_VENDOR = 0x054c
SONY_ID_PRODUCT_UPDATER = [0x033a, 0x03e2]
SONY_ID_PRODUCT_SENSER = [0x02a9, 0x0336]
SONY_MANUFACTURER = 'Sony Corporation'
SONY_MANUFACTURER_SHORT = 'Sony'
SONY_MSC_MODELS = ['DSC', 'Camcorder']


def isSonyMscCamera(info):
 """Pass a mass storage device info tuple. Guesses if the device is a camera in mass storage mode."""
 return info.manufacturer == SONY_MANUFACTURER_SHORT and info.model in SONY_MSC_MODELS

def isSonyMscUpdaterCamera(dev):
 return dev.idVendor == SONY_ID_VENDOR and dev.idProduct in SONY_ID_PRODUCT_UPDATER

def isSonySenserCamera(dev):
 return dev.idVendor == SONY_ID_VENDOR and dev.idProduct in SONY_ID_PRODUCT_SENSER

def isSonyMtpCamera(info):
 """Pass an MTP device info tuple. Guesses if the device is a camera in MTP mode."""
 operations = frozenset([
  SonyMtpExtCmdDevice.PTP_OC_SonyDiExtCmd_write,
  SonyMtpExtCmdDevice.PTP_OC_SonyDiExtCmd_read,
  SonyMtpExtCmdDevice.PTP_OC_SonyReqReconnect,
 ])
 return info.manufacturer == SONY_MANUFACTURER and info.vendorExtension == '' and operations <= info.operationsSupported

def isSonyMtpAppInstallCamera(info):
 """Pass an MTP device info tuple. Guesses if the device is a camera in app installation mode."""
 operations = frozenset([
  SonyMtpAppInstallDevice.PTP_OC_GetProxyMessageInfo,
  SonyMtpAppInstallDevice.PTP_OC_GetProxyMessage,
  SonyMtpAppInstallDevice.PTP_OC_SendProxyMessageInfo,
  SonyMtpAppInstallDevice.PTP_OC_SendProxyMessage,
 ])
 return info.manufacturer == SONY_MANUFACTURER and 'sony.net/SEN_PRXY_MSG:' in info.vendorExtension and operations <= info.operationsSupported


class SonyUsbDevice(UsbDevice):
 pass


class SonyExtCmdDevice(SonyUsbDevice, abc.ABC):
 @abc.abstractmethod
 def sendSonyExtCommand(self, cmd, data, bufferSize):
  pass


class SonyUpdaterDevice(SonyUsbDevice, abc.ABC):
 @abc.abstractmethod
 def sendSonyExtCommand(self, cmd, data, bufferSize):
  pass


class _BaseSonyMscExtCmdDevice(MscDevice):
 """Methods to communicate a camera in mass storage mode"""
 MSC_OC_ExtCmd = 0x7a

 MSC_SENSE_DeviceBusy = (0x9, 0x81, 0x81)

 def sendSonyExtCommand(self, cmd, data, bufferSize):
  command = dump8(self.MSC_OC_ExtCmd) + dump32le(cmd) + 7*b'\0'

  response = self.MSC_SENSE_DeviceBusy
  while response == self.MSC_SENSE_DeviceBusy:
   response = self.driver.sendWriteCommand(command, data)
  self._checkResponse(response)

  if bufferSize == 0:
   return b''

  response = self.MSC_SENSE_DeviceBusy
  while response == self.MSC_SENSE_DeviceBusy:
   response, data = self.driver.sendReadCommand(command, bufferSize)
  self._checkResponse(response)
  return data


class SonyMscExtCmdDevice(_BaseSonyMscExtCmdDevice, SonyExtCmdDevice):
 pass


class SonyMscUpdaterDevice(_BaseSonyMscExtCmdDevice, SonyUpdaterDevice):
 pass


class SonyMtpExtCmdDevice(MtpDevice, SonyExtCmdDevice):
 """Methods to communicate a camera in MTP mode"""

 # Operation codes (defined in libInfraMtpServer.so)
 PTP_OC_SonyDiExtCmd_write = 0x9280
 PTP_OC_SonyDiExtCmd_read = 0x9281
 PTP_OC_SonyReqReconnect = 0x9282
 PTP_OC_SonyGetBurstshotGroupNum = 0x9283
 PTP_OC_SonyGetBurstshotObjectHandles = 0x9284
 PTP_OC_SonyGetAVIndexID = 0x9285

 def sendSonyExtCommand(self, cmd, data, bufferSize):
  response = self.PTP_RC_DeviceBusy
  while response == self.PTP_RC_DeviceBusy:
   response = self.driver.sendWriteCommand(self.PTP_OC_SonyDiExtCmd_write, [cmd], data)
  self._checkResponse(response)

  if bufferSize == 0:
   return b''

  response = self.PTP_RC_DeviceBusy
  while response == self.PTP_RC_DeviceBusy:
   response, data = self.driver.sendReadCommand(self.PTP_OC_SonyDiExtCmd_read, [cmd])
  self._checkResponse(response)
  return data

 def switchToMsc(self):
  """Tells the camera to switch to mass storage mode"""
  response = self.driver.sendCommand(self.PTP_OC_SonyReqReconnect, [0])
  self._checkResponse(response)


class SonyExtCmdCamera(object):
 """Methods to send Sony external commands to a camera"""

 # DevInfoSender (libInfraDevInfoSender.so)
 SONY_CMD_DevInfoSender_GetModelInfo = (1, 1)
 SONY_CMD_DevInfoSender_GetSupportedCommandIds = (1, 2)

 # KikiLogSender (libInfraKikiLogSender.so)
 SONY_CMD_KikiLogSender_InitKikiLog = (2, 1)
 SONY_CMD_KikiLogSender_ReadKikiLog = (2, 2)

 # GpsAssist
 SONY_CMD_GpsAssist_InitGps = (3, 1)
 SONY_CMD_GpsAssist_WriteGps = (3, 2)

 # ExtBackupCommunicator (libInfraExtBackupCommunicator.so)
 SONY_CMD_ExtBackupCommunicator_GetSupportedCommandIds = (4, 1)
 SONY_CMD_ExtBackupCommunicator_NotifyBackupType = (4, 2)
 SONY_CMD_ExtBackupCommunicator_NotifyBackupStart = (4, 3)
 SONY_CMD_ExtBackupCommunicator_NotifyBackupFinish = (4, 4)
 SONY_CMD_ExtBackupCommunicator_ForcePowerOff = (4, 5)
 SONY_CMD_ExtBackupCommunicator_GetRegisterableHostNum = (4, 6)
 SONY_CMD_ExtBackupCommunicator_GetRegisteredHostNetInfo = (4, 7)
 SONY_CMD_ExtBackupCommunicator_ForceRegistHostNetInfo = (4, 8)
 SONY_CMD_ExtBackupCommunicator_GetDeviceNetInfo = (4, 9)

 # ScalarExtCmdPlugIn (libInfraScalarExtCmdPlugIn.so)
 SONY_CMD_ScalarExtCmdPlugIn_GetSupportedCommandIds = (5, 1)
 SONY_CMD_ScalarExtCmdPlugIn_NotifyScalarDlmode = (5, 2)

 # LensCommunicator (libInfraLensCommunicator.so)
 SONY_CMD_LensCommunicator_GetSupportedCommandIds = (6, 1)
 SONY_CMD_LensCommunicator_GetMountedLensInfo = (6, 2)

 # NetworkServiceInfo (libInfraNetworkServiceInfo.so)
 SONY_CMD_NetworkServiceInfo_GetSupportedCommandIds = (7, 1)
 SONY_CMD_NetworkServiceInfo_SetLiveStreamingServiceInfo = (7, 2)
 SONY_CMD_NetworkServiceInfo_GetLiveStreamingServiceInfo = (7, 3)
 SONY_CMD_NetworkServiceInfo_SetLiveStreamingSNSInfo = (7, 4)
 SONY_CMD_NetworkServiceInfo_GetLiveStreamingSNSInfo = (7, 5)
 SONY_CMD_NetworkServiceInfo_SetWifiAPInfo = (7, 6)
 SONY_CMD_NetworkServiceInfo_GetWifiAPInfo = (7, 7)
 SONY_CMD_NetworkServiceInfo_GetLiveStreamingLastError = (7, 8)
 SONY_CMD_NetworkServiceInfo_SetMultiWifiAPInfo = (7, 9)
 SONY_CMD_NetworkServiceInfo_GetMultiWifiAPInfo = (7, 10)

 ExtCmdHeader = Struct('ExtCmdHeader', [
  ('dataSize', Struct.INT32),
  ('cmd', Struct.INT16),
  ('direction', Struct.INT16),
  ('', 8),
 ])

 InitGpsRequest = Struct('InitGpsRequest', [
  ('firstDate', Struct.INT32),
  ('lastDate', Struct.INT32),
  ('one', Struct.INT32),
  ('crc32', Struct.INT32),
  ('size', Struct.INT32),
 ])

 InitGpsResponse = Struct('InitGpsResponse', [
  ('status', Struct.INT16),
  ('firstDate', Struct.INT32),
  ('lastDate', Struct.INT32),
 ])

 DataTransferHeader = Struct('DataTransferHeader', [
  ('sequence', Struct.INT32),
  ('remaining', Struct.INT32),
  ('dataSize', Struct.INT32),
 ])

 MountedLensInfo = Struct('MountedLensInfo', [
  ('type', Struct.INT32),
  ('versionMinor', Struct.INT8),
  ('versionMajor', Struct.INT8),
  ('model', Struct.STR % 4),
  ('region', Struct.STR % 4),
 ])

 LiveStreamingServiceInfo1 = Struct('LiveStreamingServiceInfo1', [
  ('service', Struct.INT32),
  ('enabled', Struct.INT8),
  ('macId', Struct.STR % 41),
  ('macSecret', Struct.STR % 41),
  ('macIssueTime', Struct.STR % 8),
  ('unknown', Struct.INT32),
 ])

 LiveStreamingServiceInfo2 = Struct('LiveStreamingServiceInfo2', [
  ('shortURL', Struct.STR % 101),
  ('videoFormat', Struct.INT32),
 ])

 LiveStreamingServiceInfo3 = Struct('LiveStreamingServiceInfo3', [
  ('enableRecordMode', Struct.INT8),
  ('videoTitle', Struct.STR % 401),
  ('videoDescription', Struct.STR % 401),
  ('videoTag', Struct.STR % 401),
 ])

 LiveStreamingSNSInfo = Struct('LiveStreamingSNSInfo', [
  ('twitterEnabled', Struct.INT8),
  ('twitterConsumerKey', Struct.STR % 1025),
  ('twitterConsumerSecret', Struct.STR % 1025),
  ('twitterAccessToken1', Struct.STR % 1025),
  ('twitterAccessTokenSecret', Struct.STR % 1025),
  ('twitterMessage', Struct.STR % 401),
  ('facebookEnabled', Struct.INT8),
  ('facebookAccessToken', Struct.STR % 1025),
  ('facebookMessage', Struct.STR % 401),
 ])

 APInfo = Struct('APInfo', [
  ('keyType', Struct.INT8),
  ('sid', Struct.STR % 33),
  ('', 1),
  ('key', Struct.STR % 65),
 ])

 def __init__(self, dev):
  self.dev = dev

 def _sendCommand(self, cmd, data=b'', writeBufferSize=0x2000, readBufferSize=0x2000):
  data = self.dev.sendSonyExtCommand(cmd[0], (self.ExtCmdHeader.pack(
   dataSize = len(data),
   cmd = cmd[1],
   direction = 0,
  ) + data).ljust(writeBufferSize, b'\0'), readBufferSize)
  if readBufferSize == 0:
   return b''
  return data[self.ExtCmdHeader.size:self.ExtCmdHeader.size+self.ExtCmdHeader.unpack(data).dataSize]

 def getModelName(self):
  """Asks for the model, for example ILCE-7. The answer also holds the serial number, which is not read here."""
  data = self._sendCommand(self.SONY_CMD_DevInfoSender_GetModelInfo)
  offset = 4 + parse32le(data[:4]) + 4
  return data[offset+1:offset+1+parse8(data[offset:offset+1])].decode('latin1')

 def switchToAppInstaller(self):
  """Tells the camera to switch to app installation mode"""
  self._sendCommand(self.SONY_CMD_ScalarExtCmdPlugIn_NotifyScalarDlmode, readBufferSize=0)


class SonyAppInstallDevice(SonyUsbDevice, abc.ABC):
 @abc.abstractmethod
 def sendMessage(self, type, data):
  pass

 @abc.abstractmethod
 def receiveMessage(self):
  pass


class SonyMtpAppInstallDevice(MtpDevice, SonyAppInstallDevice):
 # Operation codes (defined in libUsbAppDlSvr.so)
 PTP_OC_GetProxyMessageInfo = 0x9488
 PTP_OC_GetProxyMessage = 0x9489
 PTP_OC_SendProxyMessageInfo = 0x948c
 PTP_OC_SendProxyMessage = 0x948d
 PTP_OC_GetDeviceCapability = 0x940a

 PTP_RC_NoData = 0xa488
 PTP_RC_SonyDeviceBusy = 0xa489
 PTP_RC_InternalError = 0xa806
 PTP_RC_TooMuchData = 0xa809

 InfoMsgHeader = Struct('InfoMsgHeader', [
  ('', 4),# read: 0x10000 / write: 0
  ('magic', Struct.INT16),
  ('', 2),# 0
  ('dataSize', Struct.INT32),
  ('', 2),# read: 0x3000 / write: 0
  ('padding', 42),
 ], Struct.LITTLE_ENDIAN)
 InfoMsgHeaderMagic = 0xb481

 MsgHeader = Struct('MsgHeader', [
  ('type', Struct.INT16),
 ], Struct.BIG_ENDIAN)

 def _write(self, data):
  info = self.InfoMsgHeader.pack(magic=self.InfoMsgHeaderMagic, dataSize=len(data))

  response = self.PTP_RC_SonyDeviceBusy
  while response == self.PTP_RC_SonyDeviceBusy:
   response = self.driver.sendWriteCommand(self.PTP_OC_SendProxyMessageInfo, [], info)
  self._checkResponse(response)

  response = self.PTP_RC_SonyDeviceBusy
  while response == self.PTP_RC_SonyDeviceBusy:
   response = self.driver.sendWriteCommand(self.PTP_OC_SendProxyMessage, [], data)
  self._checkResponse(response)

 def _read(self):
  response, data = self.driver.sendReadCommand(self.PTP_OC_GetProxyMessageInfo, [0])
  self._checkResponse(response)
  info = self.InfoMsgHeader.unpack(data)
  if info.magic != self.InfoMsgHeaderMagic:
   raise Exception('Wrong magic')

  response, data = self.driver.sendReadCommand(self.PTP_OC_GetProxyMessage, [0])
  self._checkResponse(response, [self.PTP_RC_NoData])
  return data[:info.dataSize]

 def sendMessage(self, type, data):
  self._write(self.MsgHeader.pack(type=type) + data)

 def receiveMessage(self):
  data = self._read()
  if data == b'':
   return None, None

  type = self.MsgHeader.unpack(data).type
  data = data[self.MsgHeader.size:]
  return type, data


class SonyAppInstallCamera(object):
 """Methods to communicate a camera in app installation mode"""

 SONY_MSG_Common = 0
 SONY_MSG_Common_Start = 0x400
 SONY_MSG_Common_Hello = 0x401
 SONY_MSG_Common_Bye = 0x402

 SONY_MSG_Tcp = 1
 SONY_MSG_Tcp_ProxyConnect = 0x501
 SONY_MSG_Tcp_ProxyDisconnect = 0x502
 SONY_MSG_Tcp_ProxyData = 0x503
 SONY_MSG_Tcp_ProxyEnd = 0x504

 SONY_MSG_Rest = 2
 SONY_MSG_Rest_In = 0
 SONY_MSG_Rest_Out = 2# anything != 0

 CommonMsgHeader = Struct('CommonMsgHeader', [
  ('version', Struct.INT16),
  ('type', Struct.INT32),
  ('size', Struct.INT32),
  ('padding', 6),
 ], Struct.BIG_ENDIAN)
 CommonMsgVersion = 1

 TcpMsgHeader = Struct('TcpMsgHeader', [
  ('socketFd', Struct.INT32),
 ], Struct.BIG_ENDIAN)

 RestMsgHeader = Struct('RestMsgHeader', [
  ('type', Struct.INT16),
  ('size', Struct.INT16),
 ], Struct.BIG_ENDIAN)

 ProxyConnectMsgHeader = Struct('ProxyConnectMsgHeader', [
  ('port', Struct.INT16),
  ('hostSize', Struct.INT32),
 ], Struct.BIG_ENDIAN)

 SslDataMsgHeader = Struct('SslDataMsgHeader', [
  ('size', Struct.INT32),
 ], Struct.BIG_ENDIAN)

 ProtocolMsgHeader = Struct('ProtocolMsgHeader', [
  ('numProtocols', Struct.INT32),
 ], Struct.BIG_ENDIAN)

 ProtocolMsgProto = Struct('ProtocolMsgProto', [
  ('name', Struct.STR % 4),
  ('id', Struct.INT16),
 ], Struct.BIG_ENDIAN)
 ProtocolMsgProtos = [(b'TCPT', 0x01), (b'REST', 0x100)]

 ThreeValueMsg = Struct('ThreeValueMsg', [
  ('a', Struct.INT16),
  ('b', Struct.INT32),
  ('c', Struct.INT32),
 ], Struct.BIG_ENDIAN)

 def __init__(self, dev):
  self.dev = dev

 def receive(self):
  """Receives and parses the next message from the camera"""
  type, data = self.dev.receiveMessage()
  if type is None:
   return None

  if type == self.SONY_MSG_Common:
   header = self.CommonMsgHeader.unpack(data)
   data = data[self.CommonMsgHeader.size:header.size]
   if header.type == self.SONY_MSG_Common_Hello:
    n = self.ProtocolMsgHeader.unpack(data).numProtocols
    protos = (self.ProtocolMsgProto.unpack(data, self.ProtocolMsgHeader.size+i*self.ProtocolMsgProto.size) for i in range(n))
    return InitResponseMessage([(p.name, p.id) for p in protos])
   elif header.type == self.SONY_MSG_Common_Bye:
    raise Exception('Bye from camera')
   else:
    raise Exception('Unknown common message type: 0x%x' % header.type)

  elif type == self.SONY_MSG_Tcp:
   header = self.CommonMsgHeader.unpack(data)
   data = data[self.CommonMsgHeader.size:header.size]
   tcpHeader = self.TcpMsgHeader.unpack(data)
   data = data[self.TcpMsgHeader.size:]
   if header.type == self.SONY_MSG_Tcp_ProxyConnect:
    proxy = self.ProxyConnectMsgHeader.unpack(data)
    host = data[self.ProxyConnectMsgHeader.size:self.ProxyConnectMsgHeader.size+proxy.hostSize]
    return SslStartMessage(tcpHeader.socketFd, host.decode('latin1'), proxy.port)
   elif header.type == self.SONY_MSG_Tcp_ProxyDisconnect:
    return SslEndMessage(tcpHeader.socketFd)
   elif header.type == self.SONY_MSG_Tcp_ProxyData:
    size = self.SslDataMsgHeader.unpack(data).size
    return SslSendDataMessage(tcpHeader.socketFd, data[self.SslDataMsgHeader.size:self.SslDataMsgHeader.size+size])
   else:
    raise Exception('Unknown tcp message type: 0x%x' % header.type)

  elif type == self.SONY_MSG_Rest:
   header = self.RestMsgHeader.unpack(data)
   data = data[self.RestMsgHeader.size:self.RestMsgHeader.size+header.size]
   if header.type == self.SONY_MSG_Rest_Out:
    return ResponseMessage(data)
   elif header.type == self.SONY_MSG_Rest_In:
    return RequestMessage(data)
   else:
    raise Exception('Unknown rest message type: 0x%x' % header.type)

  else:
   raise Exception('Unknown message type: 0x%x' % type)

 def _receiveResponse(self, type):
  msg = None
  while msg is None:
   msg = self.receive()
  if not isinstance(msg, type):
   raise Exception('Wrong response: %s' % str(msg))
  return msg

 def _sendCommonMessage(self, subType, data, type=SONY_MSG_Common):
  self.dev.sendMessage(type, self.CommonMsgHeader.pack(
   version = self.CommonMsgVersion,
   type = subType,
   size = self.CommonMsgHeader.size + len(data)
  ) + data)

 def _sendTcpMessage(self, subType, socketFd, data):
  self._sendCommonMessage(subType, self.TcpMsgHeader.pack(socketFd=socketFd) + data, self.SONY_MSG_Tcp)

 def _sendRestMessage(self, subType, data):
  self.dev.sendMessage(self.SONY_MSG_Rest, self.RestMsgHeader.pack(type=subType, size=len(data)) + data)

 def emptyBuffer(self):
  """Receives and discards all pending messages from the camera"""
  msg = True
  while msg:
   msg = self.receive()

 def sendInit(self, protocols=ProtocolMsgProtos):
  """Send an initialization message to the camera"""
  data = self.ProtocolMsgHeader.pack(numProtocols=len(protocols))
  for name, id in protocols:
   data += self.ProtocolMsgProto.pack(name=name, id=id)
  self._sendCommonMessage(self.SONY_MSG_Common_Start, data)
  return self._receiveResponse(InitResponseMessage).protocols

 def sendRequest(self, data):
  """Sends a REST request to the camera. Used to start communication"""
  self._sendRestMessage(self.SONY_MSG_Rest_Out, data)
  return self._receiveResponse(ResponseMessage).data

 def sendSslData(self, req, data):
  """Sends raw SSL response data to the camera"""
  self._sendTcpMessage(self.SONY_MSG_Tcp_ProxyData, req, self.SslDataMsgHeader.pack(size=len(data)) + data)

 def sendSslEnd(self, req):
  """Lets the camera know that the SSL socket has been closed"""
  self._sendTcpMessage(self.SONY_MSG_Tcp_ProxyEnd, req, self.ThreeValueMsg.pack(a=1, b=1, c=0))

 def sendEnd(self):
  """Ends the communication with the camera"""
  self._sendCommonMessage(self.SONY_MSG_Common_Bye, self.ThreeValueMsg.pack(a=0, b=0, c=0))


