
function connectTool(id){
 if(id==="file_transfer")return fileTransferTool()
 let video=['ip_camera','device_control'].includes(id),voice=['walkie_talkie','wifi_call'].includes(id),music=id==='music_group'
 html('<p>Two phones on the same WiFi. Both keep this screen open. Share codes privately with a trusted person. Keep the tool open. Camera and microphone pause in the background.</p><video autoplay playsinline controls></video><p>1. Host creates an offer. Send the copied code to the other phone.</p><textarea id="signal" placeholder="Paste a code here"></textarea><div id="setup"></div><p>2. Guest pastes offer and creates an answer. Send it back. Host pastes answer and taps Finish.</p><div id="actions"></div>')
 let pc,dc,local,file,name,size,parts=[],received=0,host,v=document.querySelector('video'),token=session
 peerVisibility=hidden=>{if(local)for(let t of local.getTracks())t.enabled=!hidden&&id!=="walkie_talkie";if(hidden)v.pause();else if(v.srcObject)v.play().catch(()=>{})};cleanup.push(()=>peerVisibility=null)
 if(!video)v.style.height='60px'
 if(id==="device_control")$("setup").insertAdjacentHTML("beforebegin","<p>Creating an offer shares your camera and lets the connected guest switch your camera light on or off.</p>")
 function send(data){if(dc?.readyState!=='open')throw Error('Connect first');dc.send(data)}
 function setup(c){
 dc=c;c.binaryType='arraybuffer'
 c.onopen=()=>notice('Connected')
 c.onclose=()=>{if(token===session)notice('Disconnected')}
 c.onmessage=async e=>{
 if(token!==session)return
 if(id==='device_control'&&host&&e.data==='light'){
 let track=local.getVideoTracks()[0]
 if(track.getCapabilities().torch)await track.applyConstraints({advanced:[{torch:!track.getSettings().torch}]})
 else notice('Camera torch control unavailable')
 return}
 if(id!=='file_transfer'&&!music)return
 if(typeof e.data==='string'){
 if(e.data==='play'&&music&&file){v.play();return}
 if(e.data==='end'&&received===size&&size>0){
 file=new Blob(parts,{type:music?'audio/mpeg':'application/octet-stream'});parts=[];received=size=0
 notice('Received '+name,'Review the file name before saving.')
 if(music)attach(file);return}
 try{let meta=JSON.parse(e.data);size=Number(meta.size);name=String(meta.name).replace(/[^\w. -]/g,'_').slice(-90);received=0;parts=[]}catch{}
 }else if(received+e.data.byteLength<=size&&size<=20000000){received+=e.data.byteLength;parts.push(e.data)}
 }
 }
 function attach(f){let url=URL.createObjectURL(f);v.src=url;cleanup.push(()=>URL.revokeObjectURL(url))}
 async function pair(first){
 if(pc)throw Error('Reopen the tool to start another session')
 host=first
 let remote=first?null:JSON.parse($('signal').value)
 if(voice||video&&host){local=await media(voice?{audio:true}:{video:{facingMode:'environment'}})
 if(id==='walkie_talkie')local.getAudioTracks()[0].enabled=false
 if(video){v.srcObject=local;v.muted=true}}
 pc=new RTCPeerConnection({iceServers:[]});cleanup.push(()=>pc.close())
 pc.onconnectionstatechange=()=>{if(token===session&&['failed','disconnected'].includes(pc.connectionState))notice('Connection failed','Check local network access and WiFi client isolation.')}
 pc.ontrack=e=>{v.srcObject=e.streams[0];v.play().catch(()=>{})}
 if(local)local.getTracks().forEach(t=>pc.addTrack(t,local))
 if(host)setup(pc.createDataChannel('toolbox'));else{pc.ondatachannel=e=>setup(e.channel);await pc.setRemoteDescription(remote)}
 await pc.setLocalDescription(host?await pc.createOffer():await pc.createAnswer())
 await new Promise(resolve=>{if(pc.iceGatheringState==='complete')resolve();pc.onicegatheringstatechange=()=>{if(pc.iceGatheringState==='complete')resolve()};setTimeout(resolve,3500)})
 $('signal').value=JSON.stringify(pc.localDescription);N.copy($('signal').value);notice(host?'Offer copied':'Answer copied')
 }
 for(let [label,fn] of [['Create offer',()=>pair(true)],['Create answer',()=>pair(false)],['Finish',()=>pc.setRemoteDescription(JSON.parse($('signal').value))],['Copy code',()=>N.copy($('signal').value)]])$('setup').append(button(label,fn))
 if(id==='walkie_talkie'){let b=button('Hold to talk',()=>{});b.onpointerdown=e=>{b.setPointerCapture(e.pointerId);if(local)local.getAudioTracks()[0].enabled=true};b.onlostpointercapture=()=>{if(local)local.getAudioTracks()[0].enabled=false}}
 if(id==='device_control')button('Toggle host camera light',()=>send('light'))
 if(id==='file_transfer'||music){
 $('actions').innerHTML='<input type="file" id="share"><p>Maximum 20 MB'+(music?' · use MP3. Start is approximate.':'')+'</p>'
 button('Send',async()=>{let f=$('share').files[0];if(!f||!f.size||f.size>20000000)throw Error('Select a file up to 20 MB');send(JSON.stringify({size:f.size,name:f.name}));if(music)attach(f)
 for(let i=0;i<f.size;i+=16384){while(dc.bufferedAmount>256000&&dc.readyState==='open')await new Promise(r=>setTimeout(r,40));send(await f.slice(i,i+16384).arrayBuffer())}
 send('end');notice('Sent')})
 if(music)button('Play together',()=>{send('play');v.play()})
 else button('Save received file',()=>{if(file)writeFile(name,'application/octet-stream',file)})
 }
 button('Disconnect',()=>{leave();notice('Disconnected')})
}

let peerVisibility=null
