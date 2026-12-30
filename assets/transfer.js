const transferByteLabel=n=>{
 if(!Number.isFinite(n)||n<0)return 'Size unknown'
 const units=['B','KB','MB','GB','TB'];let i=0
 while(n>=1000&&i<units.length-1){n/=1000;i++}
 return (i?n.toLocaleString(undefined,{maximumFractionDigits:1}):String(n))+' '+units[i]
}
function fileTransferTool(){
 const token=session
 let state={},lastUrl='',peerBack=null
 const native=typeof N.transferAction==='function'&&typeof N.transferStatus==='function'
 const nativeAction=(op,arg='')=>{
  if(!native)return notice('Android required','Open this utility in Tebza Toolbox on Android.')
  N.transferAction(op,String(arg))
 }
 html('<div id="transferNative"><div class="transfer-card transfer-selection"><div class="transfer-heading"><div><h3>Selected files</h3><p id="transferSummary">No files selected</p></div><button id="transferPick" class="on">+ Add files</button></div><div id="transferFiles"></div><button id="transferClear">Clear selection</button><p id="transferMessage" role="status"></p><div id="transferCopyProgress" hidden><progress id="transferCopyBar" max="100"></progress><p id="transferCopyText"></p><button id="transferCancelCopy">Stop saving</button></div></div><h3 class="transfer-method-title">Choose a method</h3><div class="transfer-method-tabs"><button id="transferAndroidTab" class="on" aria-pressed="true"><span>↗</span>Quick Share &amp; apps</button><button id="transferBrowserTab" aria-pressed="false"><span>◎</span>Local browser</button><button id="transferPeer"><span>⇄</span>Toolbox-to-Toolbox</button></div><div id="transferAndroidMethod" class="transfer-card"><h3>Send with Android</h3><p>Share through Quick Share, Bluetooth, email, messaging or cloud apps when available.</p><button class="on transfer-wide" id="transferShare">Open Android share menu</button><details><summary>How it works</summary><p>Android displays only compatible options supplied by your phone and installed apps. Toolbox does not impose a file-size limit; the receiving app controls transfer progress, limits and delivery.</p></details></div><div id="transferBrowserMethod" class="transfer-card" hidden><h3>Local Wi-Fi / Ethernet</h3><p>Download the selected files on another device with its browser. No installation or internet relay.</p><label class="transfer-check"><input id="transferTrust" type="checkbox"> Trusted local network only. The random link is private, but HTTP is not encrypted.</label><button id="transferBrowser" class="transfer-wide on">Start local link</button><div id="transferBrowserLive" hidden><label>Open this link on the other device<input id="transferUrl" readonly aria-label="Local transfer link"></label><div class="row"><button id="transferLinkCopy">Copy link</button><button id="transferQR">Show QR code</button></div><div id="transferQRBox"></div><p id="transferBrowserStats"></p><button id="transferStopBrowser" class="transfer-wide">Stop local link</button><p class="transfer-subtle">Keep this screen awake. The link closes when you leave or after 20 minutes. Anyone on this network who knows it can download selected files.</p></div></div><details class="transfer-card transfer-subtle"><summary>Receiving, USB &amp; other methods</summary><p>To receive from an Android app, tap Share and choose Tebza Toolbox to review, save a copy or forward files. Quick Share and Bluetooth receive are managed by Android. Direct encrypted Toolbox-to-Toolbox works with both devices on the same Wi-Fi and supports one file up to 20 MB.</p><p>For USB transfer, connect a data cable and select File transfer on your phone if available. Android controls USB mode.</p></details></div><div id="transferPeerPanel" hidden></div>')
 function setButtons(){
  let n=state.files?.length||0,busy=!!state.busy,sharing=!!state.browserUrl
  $('transferPick').disabled=busy||sharing||n>=100
  $('transferClear').disabled=busy||!n||sharing
  $('transferShare').disabled=busy||!n||sharing
  $('transferBrowser').disabled=busy||!n||sharing||!$('transferTrust').checked
  $('transferTrust').disabled=busy||sharing
  $('transferPeer').disabled=busy||sharing
  $('transferFiles').querySelectorAll('button').forEach(b=>b.disabled=busy||sharing)
 }
 function update(next){
  if(token!==session||current?.id!=='file_transfer'||!$('transferNative'))return
  state=next||{};let files=Array.isArray(state.files)?state.files:[]
  $('transferSummary').textContent=files.length?files.length+' file'+(files.length===1?'':'s')+' · '+transferByteLabel(state.knownBytes||0)+(state.unknown?' + '+state.unknown+' unknown size':''):'No files selected'
  $('transferFiles').replaceChildren()
  files.forEach((file,i)=>{
   let row=document.createElement('div');row.className='transfer-file'
   let info=document.createElement('div'),name=document.createElement('b'),detail=document.createElement('span');name.textContent=file.name;detail.textContent=transferByteLabel(file.size)+' · '+file.type;info.append(name,detail);row.append(info)
   let save=document.createElement('button'),remove=document.createElement('button');save.textContent='Save copy';remove.textContent='×';remove.setAttribute('aria-label','Remove '+file.name);save.onclick=()=>nativeAction('save',i);remove.onclick=()=>nativeAction('remove',i);row.append(save,remove);$('transferFiles').append(row)
  })
  $('transferCopyProgress').hidden=!state.copying
  if(state.copying){let p=$('transferCopyBar');if(state.copyingSize>=0)p.value=state.copyingSize?Math.min(100,100*state.copied/state.copyingSize):0;else p.removeAttribute('value');$('transferCopyText').textContent=transferByteLabel(state.copied||0)+(state.copyingSize>=0?' / '+transferByteLabel(state.copyingSize):' copied')}
  const url=state.browserUrl||'';$('transferBrowserLive').hidden=!url
  if(url){$('transferAndroidTab').disabled=true;methods('browser')}else $('transferAndroidTab').disabled=false
  if(url!==lastUrl){$('transferUrl').value=url;$('transferQRBox').replaceChildren();$('transferQR').textContent='Show QR code';lastUrl=url}
  $('transferBrowserStats').textContent=transferByteLabel(state.sent||0)+' streamed · '+(state.downloads||0)+' / '+files.length+' distinct files served'
  if(!url)$('transferTrust').checked=false
  setButtons()
  $('transferMessage').textContent=state.message||'Choose a transfer method'
  if($('transferPeerPanel').hidden)notice(state.message||'Choose a transfer method')
 }
 window.transferUpdate=update
 let method='android'
 function methods(which){
  method=which
  $('transferAndroidMethod').hidden=which!=='android';$('transferBrowserMethod').hidden=which!=='browser'
  for(let [id,active] of [['transferAndroidTab',which==='android'],['transferBrowserTab',which==='browser']]){$(id).classList.toggle('on',active);$(id).setAttribute('aria-pressed',String(active))}
 }
 $('transferAndroidTab').onclick=()=>methods('android')
 $('transferBrowserTab').onclick=()=>methods('browser')
 $('transferPick').onclick=()=>nativeAction('pick')
 $('transferClear').onclick=()=>nativeAction('clear')
 $('transferShare').onclick=()=>nativeAction('share')
 $('transferBrowser').onclick=()=>nativeAction('browser')
 $('transferTrust').onchange=setButtons
 $('transferStopBrowser').onclick=()=>nativeAction('stopBrowser')
 $('transferCancelCopy').onclick=()=>nativeAction('cancelCopy')
 $('transferLinkCopy').onclick=()=>{if(lastUrl)N.copy(lastUrl)}
 $('transferQR').onclick=async()=>{
  const url=lastUrl;if(!url)return
  if($('transferQRBox').children.length){$('transferQRBox').replaceChildren();$('transferQR').textContent='Show QR code';return}
  try{
   if(!window.qrcode)await loadLib('qrcode')
   if(token!==session||lastUrl!==url)return
   let qr=qrcode(0,'M');qr.addData(url);qr.make();$('transferQRBox').innerHTML=qr.createImgTag(5,20);$('transferQRBox').firstElementChild.alt='Private local file transfer URL';$('transferQR').textContent='Hide QR code'
  }catch{notice('QR code unavailable','Copy or type the link instead.')}
 }
 $('transferPeer').onclick=()=>{
  $('transferNative').hidden=true;$('transferPeerPanel').hidden=false
  peerBack=peerFileTransfer($('transferPeerPanel'),()=>{if(peerBack)peerBack();peerBack=null;$('transferPeerPanel').hidden=true;$('transferNative').hidden=false;update(state)})
 }
 // onLive keeps the queue UI alive when the system picker/chooser opens.
 // Direct peer sessions close on backgrounding; the native LAN listener independently closes in onPause.
 onLive(()=>{if(peerBack)peerBack('background')},()=>{if(native)try{update(JSON.parse(N.transferStatus()))}catch{}})
 cleanup.push(()=>{if(peerBack)peerBack();if(window.transferUpdate===update)window.transferUpdate=null})
 if(native)try{update(JSON.parse(N.transferStatus()))}catch{update({})}else update({message:'Android file picker and sharing are available in the installed app.'})
}

const MAX_PEER_FILE=20000000
function peerFileTransfer(panel,back){
 panel.innerHTML='<div class="transfer-card"><button id="peerBack">‹ All transfer methods</button><h3>Direct peer transfer</h3><p>On both phones with the same Toolbox version, open this screen. Select a file before pairing. The connection is encrypted by WebRTC; exchange the codes only with the intended receiver. Wi-Fi with client isolation may block discovery.</p><label>File to send<input type="file" id="share"></label><p class="transfer-subtle">One file, up to 20 MB. You can receive without selecting a file.</p><h3>Pair the phones</h3><label>Pairing code<textarea id="signal" maxlength="32768" placeholder="Create or paste a pairing code"></textarea></label><div class="row"><button id="peerOffer">Create offer</button><button id="peerAnswer">Create answer</button></div><div class="row"><button id="peerCopy">Copy code</button><button id="peerFinish">Finish</button></div><p id="peerInstructions">Sender creates offer → receiver pastes and creates answer → sender pastes answer and taps Finish.</p><button id="peerDisconnect">Disconnect</button></div><div class="transfer-card"><h3>Transfer</h3><button id="peerSend" class="on">Send</button><div id="peerIncoming" hidden><p id="peerIncomingInfo"></p><div class="row"><button id="peerAccept" class="on">Accept file</button><button id="peerReject">Decline</button></div></div><progress id="peerProgress" max="100" value="0"></progress><p id="peerStatus" role="status">Not connected</p><div class="row"><button id="peerCancel">Cancel transfer</button><button id="peerSave">Save received file</button><button id="peerDiscard">Discard received</button></div></div>'
 let pc=null,dc=null,outgoing=null,incoming=null,receivedFile=null,connecting=false,disposed=false,connectionToken=0,pairTimer=null
 const $p=id=>panel.querySelector('#'+id)
 const status=(heading,detail='')=>{if(!disposed){$p('peerStatus').textContent=heading+(detail?' — '+detail:'');notice(heading,detail)}}
 const peerOpen=()=>dc?.readyState==='open'
 const controls=()=>{
  const activeTransfer=!!outgoing||!!incoming
  for(let id of ['peerOffer','peerAnswer'])$p(id).disabled=!!pc||connecting
  $p('peerFinish').disabled=!pc||!connecting||pc.signalingState!=='have-local-offer'
  $p('peerCopy').disabled=!$p('signal').value
  $p('share').disabled=!!pc||connecting
  $p('peerDisconnect').disabled=!pc
  $p('peerSend').disabled=!peerOpen()||activeTransfer||!$p('share').files[0]
  $p('peerCancel').disabled=!activeTransfer
  $p('peerIncoming').hidden=!incoming||incoming.accepted
  $p('peerSave').disabled=!receivedFile||activeTransfer
  $p('peerDiscard').disabled=!receivedFile||activeTransfer
 }
 function disconnect(message='Disconnected'){
  connectionToken++;clearTimeout(pairTimer);pairTimer=null;if(dc)try{dc.close()}catch{}if(pc)try{pc.close()}catch{}
  pc=null;dc=null;connecting=false;outgoing=null;incoming=null;if(disposed)receivedFile=null
  if(!disposed){$p('signal').value='';$p('peerProgress').value=0;status(message);controls()}
 }
 const sendJson=obj=>{if(!peerOpen())throw Error('Connect first');dc.send(JSON.stringify(obj))}
 function error(e){if(!disposed){status('Transfer could not complete',e?.message||'Try again');controls()}}
 async function hash(blob){return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await blob.arrayBuffer())),b=>b.toString(16).padStart(2,'0')).join('')}
 const nameOf=value=>Array.from(String(value||'received file')).map(c=>{let n=c.codePointAt(0);return n<32||n===127||c==='/'||n===92||n>=0x202a&&n<=0x202e||n>=0x2066&&n<=0x2069?'_':c}).join('').trim().slice(0,160)||'received file'
 const mimeOf=value=>typeof value==='string'&&/^[\w!#$&^.+-]+\/[\w!#$&^.+-]+$/.test(value)?value:'application/octet-stream'
 function progress(read,size){$p('peerProgress').value=size?Math.min(100,read/size*100):100}
 function failIncoming(text){if(incoming){let id=incoming.id;incoming=null;try{sendJson({type:'cancel',id})}catch{}}status(text);controls()}
 async function sendBytes(task,channel){
  if(outgoing!==task||dc!==channel||!peerOpen())return
  task.sending=true
  try{
   for(let i=0;i<task.file.size;i+=16384){
    let start=Date.now()
    while(channel.bufferedAmount>256000&&outgoing===task&&peerOpen()){
     if(Date.now()-start>30000)throw Error('Connection stalled')
     await new Promise(r=>setTimeout(r,30))
    }
    if(outgoing!==task||!peerOpen())return
    const chunk=await task.file.slice(i,i+16384).arrayBuffer()
    if(outgoing!==task||!peerOpen())return
    channel.send(chunk);if(Date.now()-(task.lastUpdate||0)>200){task.lastUpdate=Date.now();progress(i+chunk.byteLength,task.file.size);status('Sending',transferByteLabel(i+chunk.byteLength)+' / '+transferByteLabel(task.file.size))}
   }
   if(outgoing!==task||!peerOpen())return
   progress(task.file.size,task.file.size);task.awaitingAck=true;sendJson({type:'end',id:task.id});status('Awaiting receiver integrity check')
  }catch(e){if(outgoing===task){outgoing=null;try{sendJson({type:'cancel',id:task.id})}catch{}error(e)}}
 }
 function setup(channel,token){
  dc=channel;channel.binaryType='arraybuffer'
  channel.onopen=()=>{if(connectionToken!==token)return;clearTimeout(pairTimer);pairTimer=null;connecting=false;status('Connected','Choose Send, or wait for a file offer.');controls()}
  channel.onclose=()=>{if(connectionToken===token)disconnect('Disconnected')}
  channel.onerror=()=>{if(connectionToken===token)disconnect('Connection interrupted')}
  channel.onmessage=async({data})=>{
   if(connectionToken!==token||disposed||dc!==channel)return
   if(typeof data!=='string'){
    if(!incoming?.accepted||incoming.validating||!(data instanceof ArrayBuffer)||data.byteLength===0||data.byteLength>16384||incoming.read+data.byteLength>incoming.size){failIncoming('Invalid or unexpected data');return}
    incoming.parts.push(data);incoming.read+=data.byteLength;if(Date.now()-(incoming.lastUpdate||0)>200){incoming.lastUpdate=Date.now();progress(incoming.read,incoming.size);status('Receiving',transferByteLabel(incoming.read)+' / '+transferByteLabel(incoming.size))}return
   }
   if(data.length>2048)return
   let msg;try{msg=JSON.parse(data)}catch{return}
   if(!msg||typeof msg.type!=='string'||typeof msg.id!=='string'||!/^[0-9a-f]{32}$/.test(msg.id))return
   if(msg.type==='offer'){
    if(incoming||outgoing||receivedFile||!Number.isInteger(msg.size)||msg.size<0||msg.size>MAX_PEER_FILE||typeof msg.hash!=='string'||!/^[0-9a-f]{64}$/.test(msg.hash)||typeof msg.name!=='string'){try{sendJson({type:'decline',id:msg.id})}catch{}return}
    incoming={id:msg.id,size:msg.size,hash:msg.hash,name:nameOf(msg.name),mime:mimeOf(msg.mime),accepted:false,parts:[],read:0}
    $p('peerIncomingInfo').textContent=incoming.name+' · '+transferByteLabel(incoming.size);status('Incoming file','Review the name and size, then accept or decline.');controls();return
   }
   if(msg.type==='accept'&&outgoing?.id===msg.id&&!outgoing.sending){sendBytes(outgoing,channel);return}
   if(msg.type==='decline'&&outgoing?.id===msg.id){outgoing=null;status('Receiver declined the file');controls();return}
   if(msg.type==='cancel'){
    let changed=false;if(outgoing?.id===msg.id){outgoing=null;changed=true}if(incoming?.id===msg.id){incoming=null;changed=true}if(changed){status('Transfer cancelled');controls()}return
   }
   if(msg.type==='end'&&incoming?.id===msg.id&&incoming.accepted&&!incoming.validating){
    let task=incoming
    if(task.read!==task.size){failIncoming('Incomplete file rejected');return}
    task.validating=true;let blob=new Blob(task.parts,{type:task.mime});task.parts=[];status('Verifying received file…')
    try{
     let actual=await hash(blob);if(connectionToken!==token||incoming!==task)return
     if(actual!==task.hash){failIncoming('Integrity check failed. File rejected.');return}
     receivedFile={blob,name:task.name,mime:task.mime};incoming=null;sendJson({type:'ack',id:task.id});progress(task.size,task.size);status('Received '+task.name,'Integrity verified; save the file to keep it.');controls()
    }catch{if(incoming===task)failIncoming('Could not verify file')}
    return
   }
   if(msg.type==='ack'&&outgoing?.id===msg.id&&outgoing.awaitingAck){status('Recipient verified file',outgoing.file.name+' · Ask recipient to save it.');outgoing=null;controls()}
  }
 }
 function description(type){
  let s=$p('signal').value.trim()
  if(s.length>32768)throw Error('Pairing code is too large')
  let d;try{d=JSON.parse(s)}catch{throw Error('Paste a valid pairing code')}
  if(d?.type!==type||typeof d.sdp!=='string'||d.sdp.length>32000)throw Error('Expected a '+type+' pairing code')
  if(!d.sdp.includes('a=candidate:'))throw Error('The code has no local address. Connect both devices to the same Wi-Fi and create a new code.')
  return {type,sdp:d.sdp}
 }
 async function pair(host){
  if(pc||connecting)throw Error('Disconnect before pairing again')
  let remote=host?null:description('offer'),token=++connectionToken
  if(typeof RTCPeerConnection!=='function')throw Error('Peer connection unavailable; use Android share or local browser')
  connecting=true
  try{
   const peer=new RTCPeerConnection({iceServers:[]});pc=peer;controls()
   peer.onconnectionstatechange=()=>{if(connectionToken===token&&['failed','disconnected','closed'].includes(peer.connectionState))disconnect('Connection lost. Check local Wi-Fi and isolation.')}
   if(host)setup(peer.createDataChannel('toolbox-transfer-v2',{ordered:true}),token)
   else{peer.ondatachannel=e=>{if(connectionToken===token&&e.channel.label==='toolbox-transfer-v2')setup(e.channel,token);else e.channel.close()};await peer.setRemoteDescription(remote)}
   await peer.setLocalDescription(host?await peer.createOffer():await peer.createAnswer())
   await new Promise(resolve=>{
    if(peer.iceGatheringState==='complete'){resolve();return}
    let timeout=setTimeout(done,6000);function done(){clearTimeout(timeout);peer.removeEventListener('icegatheringstatechange',ready);resolve()}
    function ready(){if(peer.iceGatheringState==='complete')done()}
    peer.addEventListener('icegatheringstatechange',ready)
   })
   if(connectionToken!==token||pc!==peer)return
   if(!peer.localDescription?.sdp?.includes('a=candidate:'))throw Error('No local connection address found. Check Wi-Fi, or use Android share or local browser.')
   $p('signal').value=JSON.stringify(peer.localDescription);N.copy($p('signal').value)
   if(!peerOpen())status(host?'Offer copied':'Answer copied',host?'Give this to receiver, then paste their answer.':'Give this back to sender to Finish.');controls()
   if(!host&&!peerOpen())pairTimer=setTimeout(()=>{if(connectionToken===token&&!peerOpen())disconnect('Pairing timed out. Exchange fresh codes on both devices.')},120000)
  }catch(e){if(connectionToken===token)disconnect();throw e}
 }
 const click=(id,fn)=>$p(id).onclick=async()=>{try{await fn()}catch(e){error(e)}}
 click('peerOffer',()=>pair(true));click('peerAnswer',()=>pair(false));click('peerFinish',async()=>{let remote=description('answer');if(!pc||pc.signalingState!=='have-local-offer')throw Error('Create an offer first');await pc.setRemoteDescription(remote);if(!peerOpen()){status('Connecting…');let token=connectionToken;clearTimeout(pairTimer);pairTimer=setTimeout(()=>{if(connectionToken===token&&!peerOpen())disconnect('Connection timed out. Check Wi-Fi and client isolation.')},20000)}controls()})
 click('peerCopy',()=>N.copy($p('signal').value));click('peerDisconnect',()=>disconnect())
 click('peerSend',async()=>{
  if(!peerOpen()||outgoing||incoming)throw Error('Connect first and wait for any active transfer')
  let file=$p('share').files[0];if(!file||file.size>MAX_PEER_FILE)throw Error('Select a file up to 20 MB')
  let id=Array.from(crypto.getRandomValues(new Uint8Array(16)),b=>b.toString(16).padStart(2,'0')).join(''),task={id,file,sending:false}
  outgoing=task;controls();$p('peerProgress').value=0;status('Preparing file integrity check')
  try{let checksum=await hash(file);if(outgoing!==task||!peerOpen())return;sendJson({type:'offer',id,size:file.size,name:nameOf(file.name),mime:mimeOf(file.type),hash:checksum});status('Waiting for receiver to accept')}
  catch(e){if(outgoing===task)outgoing=null;throw e}
 })
 click('peerAccept',()=>{if(!incoming||incoming.accepted)return;incoming.accepted=true;$p('peerProgress').value=0;sendJson({type:'accept',id:incoming.id});status('Waiting for file data');controls()})
 click('peerReject',()=>{if(!incoming)return;sendJson({type:'decline',id:incoming.id});incoming=null;status('File declined');controls()})
 click('peerCancel',()=>{let task=outgoing||incoming;if(!task)return;outgoing=incoming=null;if(peerOpen())sendJson({type:'cancel',id:task.id});status('Transfer cancelled');controls()})
 click('peerSave',()=>{if(!receivedFile)return;let f=receivedFile;writeFile(f.name,f.mime,f.blob);status('Choose a destination','Save in Android’s file picker.');controls()})
 click('peerDiscard',()=>{receivedFile=null;status('Received file discarded from memory');controls()})
 $p('signal').oninput=controls;$p('share').onchange=controls;$p('peerBack').onclick=back
 controls()
 return reason=>{
  if(reason==='background'){if(pc)disconnect('Peer session stopped in background. Pair again.');return}
  disposed=true;disconnect();panel.replaceChildren()
 }
}
