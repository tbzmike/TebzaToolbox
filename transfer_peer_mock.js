// Test-only in-origin asynchronous transport. Production uses RTCPeerConnection.
(() => {
 class MockChannel {
  constructor(key,host){
   this.label='toolbox-transfer-v2';this.readyState='connecting';this.bufferedAmount=0;this.host=host
   this.bus=new BroadcastChannel('test-peer-'+key)
   this.bus.onmessage=e=>{
    if(e.data.sender===this.host)return
    if(e.data.type==='open'){this.open();this.bus.postMessage({sender:this.host,type:'ready'});}
    else if(e.data.type==='ready')this.open()
    else if(e.data.type==='data'&&this.readyState==='open')this.onmessage?.({data:e.data.value})
    else if(e.data.type==='close'){this.readyState='closed';this.bus.close();this.onclose?.()}
   }
  }
  open(){if(this.readyState==='connecting'){this.readyState='open';this.onopen?.()}}
  begin(){this.bus.postMessage({sender:this.host,type:'open'})}
  send(value){if(this.readyState!=='open')throw Error('Mock channel closed');this.bus.postMessage({sender:this.host,type:'data',value})}
  close(){if(this.readyState==='closed')return;this.readyState='closed';this.bus.postMessage({sender:this.host,type:'close'});this.bus.close();this.onclose?.()}
 }
 class MockPC extends EventTarget {
  constructor(){super();this.connectionState='new';this.iceGatheringState='complete';this.signalingState='stable'}
  createDataChannel(){this.key='k'+Math.random().toString(36).slice(2);return this.channel=new MockChannel(this.key,true)}
  async createOffer(){return {type:'offer',sdp:'a=candidate:'+this.key}}
  async createAnswer(){return {type:'answer',sdp:'a=candidate:'+this.key}}
  async setLocalDescription(d){this.localDescription=d;this.signalingState=d.type==='offer'?'have-local-offer':'stable'}
  async setRemoteDescription(d){
   this.remoteDescription=d
   if(d.type==='offer'){this.key=d.sdp.slice('a=candidate:'.length);this.signalingState='have-remote-offer';this.channel=new MockChannel(this.key,false);this.ondatachannel?.({channel:this.channel})}
   else {this.signalingState='stable';this.channel.begin()}
  }
  close(){this.channel?.close();this.connectionState='closed'}
 }
 window.RTCPeerConnection=MockPC
})();
