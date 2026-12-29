
function audioContext(){let a=new AudioContext();cleanup.push(()=>{if(a.state!=='closed')a.close().catch(()=>{})});a.resume().catch(()=>{});return a}
function beep(freq,length,a=null){
 let own=!a;if(!a)a=new AudioContext();if(own){let close=()=>{if(a.state!=='closed')a.close().catch(()=>{})};cleanup.push(close);a.resume().catch(()=>{});a.__finish=()=>{close();let j=cleanup.indexOf(close);if(j>=0)cleanup.splice(j,1)}}
 let gain=a.createGain(),o=a.createOscillator();if(own)o.onended=a.__finish;o.frequency.value=freq;o.connect(gain);gain.connect(a.destination);gain.gain.value=.08;o.start();o.stop(a.currentTime+length)
}
function soundTool(id){
 html('<audio controls></audio>')
 let audio=document.querySelector('audio'),obj
 function play(blob){if(obj)URL.revokeObjectURL(obj);audio.src=obj=URL.createObjectURL(blob)}
 cleanup.push(()=>{audio.pause();if(obj)URL.revokeObjectURL(obj)})
 if(id==='music_player'||id==='audio_editor'){
 onLive(()=>audio.pause(),()=>{});
 $('body').insertAdjacentHTML('afterbegin','<input id="song" type="file" accept="audio/*">')
 $('song').onchange=()=>play($('song').files[0])
 if(id==='audio_editor'){
 $('body').insertAdjacentHTML('beforeend','<label>Start seconds<input type="number" id="a" min="0" step=".01" value="0"></label><label>End seconds<input type="number" id="b" min="0" step=".01" value="10"></label><label>Gain (dB)<input type="number" id="audioGain" min="-30" max="12" step="1" value="0"></label><div class="row"><label>Fade in (s)<input type="number" id="audioFadeIn" min="0" step=".1" value="0"></label><label>Fade out (s)<input type="number" id="audioFadeOut" min="0" step=".1" value="0"></label></div><label><input type="checkbox" id="audioNormalize"> Normalize peak to −1 dB before gain</label><p id="audioDuration">Choose an audio file.</p>')
 let autoDuration=true;$('b').oninput=()=>autoDuration=false;$('song').onchange=()=>{autoDuration=true;play($('song').files[0])};audio.onloadedmetadata=()=>{if(Number.isFinite(audio.duration)){if(autoDuration)$('b').value=audio.duration.toFixed(3);$('audioDuration').textContent='Duration · '+audio.duration.toFixed(2)+' seconds'}}
 let processing=false
 async function convert(stereo,preview){
 if(processing)return
 let token=session,file=$('song').files[0];if(!file||file.size>16000000)throw Error('Select an audio file below 16 MB');if(audio.duration>600)throw Error('Choose audio up to ten minutes for mobile memory safety')
 let from=$('a').valueAsNumber,to=$('b').valueAsNumber,db=$('audioGain').valueAsNumber,fi=$('audioFadeIn').valueAsNumber,fo=$('audioFadeOut').valueAsNumber,normalize=$('audioNormalize').checked
 if(![from,to,db,fi,fo].every(Number.isFinite)||from<0||to<=from||db< -30||db>12||fi<0||fo<0)throw Error('Check trim, gain and fade values')
 processing=true;let ac=new AudioContext();try{
 let buf=await ac.decodeAudioData(await file.arrayBuffer()),rate=buf.sampleRate,start=Math.floor(from*rate),end=Math.min(buf.length,Math.floor(to*rate)),n=end-start,channels=stereo?Math.min(2,buf.numberOfChannels):1
 if(token!==session||!toolForeground)return
 if(!(n>0&&n*channels*2<=23000000))throw Error('Check trim times or shorten the clip (23 MB WAV limit)')
 let raw=new ArrayBuffer(44+2*n*channels),d=new DataView(raw),left=buf.getChannelData(0),right=buf.getChannelData(buf.numberOfChannels>1?1:0),gain=Math.pow(10,db/20),peak=0
 function sample(j,c){return channels===1?(left[j]+right[j])/2:c===0?left[j]:right[j]}
 if(normalize){for(let i=start;i<end;i++)for(let c=0;c<channels;c++)peak=Math.max(peak,Math.abs(sample(i,c)));if(peak>0)gain*=Math.pow(10,-1/20)/peak}
 function str(i,s){for(let j=0;j<s.length;j++)d.setUint8(i+j,s.charCodeAt(j))}
 str(0,'RIFF');str(8,'WAVEfmt ');str(36,'data')
 for(let [i,v] of [[4,36+n*2*channels],[16,16],[24,rate],[28,rate*2*channels],[40,n*2*channels]])d.setUint32(i,v,true)
 for(let [i,v] of [[20,1],[22,channels],[32,2*channels],[34,16]])d.setUint16(i,v,true)
 for(let i=0;i<n;i++){let fade=Math.min(1,fi?i/(fi*rate):1,fo?(n-1-i)/(fo*rate):1);for(let c=0;c<channels;c++){let x=Math.max(-1,Math.min(1,sample(start+i,c)*gain*fade));d.setInt16(44+2*(i*channels+c),Math.round(32767*x),true)}}
 if(token===session&&toolForeground){let result=new Blob([raw],{type:'audio/wav'});if(preview){let old=audio.onloadedmetadata;audio.onloadedmetadata=null;play(result);audio.onloadedmetadata=()=>{audio.onloadedmetadata=old;if(token===session&&toolForeground)audio.play().catch(()=>{})};notice('Edited preview','Export to save your edited WAV.')}else{writeFile(stereo?'trim-stereo.wav':'trim.wav','audio/wav',result);notice('WAV ready',channels+' channel(s) · '+(n/rate).toFixed(2)+' s')}}
 }finally{if(ac.state!=='closed')await ac.close().catch(()=>{});processing=false}
 }
 button('Preview edited clip',()=>convert(true,true));button('Export mono WAV',()=>convert(false,false));button('Export stereo WAV',()=>convert(true,false))

 }return}
 if(id!=='voice_recorder')audio.hidden=true
 if(id==='tone_generator'||id==='metronome'){
 let met=id==='metronome'
 $('body').insertAdjacentHTML('beforeend','<label>'+(met?'BPM':'Frequency Hz')+'<input id="hz" type="number" value="'+(met?100:440)+'"></label>')
 let ac=null,job=null,autoStop=null
 function stopSound(show=false){clearInterval(job);clearTimeout(autoStop);job=autoStop=null;if(ac){let a=ac;ac=null;if(a.state!=='closed')a.close().catch(()=>{})}if(show)notice('Stopped')}
 button('Play',()=>{let v=+$('hz').value;if(!Number.isFinite(v)||v<20||v>(met?300:18000))throw Error('Check range');stopSound();ac=new AudioContext();ac.resume().catch(()=>{});if(met){beep(800,.04,ac);job=setInterval(()=>{if(ac&&toolForeground)beep(800,.04,ac)},60000/v)}else {beep(v,30,ac);autoStop=setTimeout(()=>stopSound(true),30000)}notice(met?v+' BPM':v+' Hz · up to 30 s')})
 button('Stop',()=>stopSound(true));cleanup.push(()=>stopSound());onLive(()=>stopSound(true),()=>{});return}
 let rec,blob,stream,ac,timer,opening=false,request=0,wanted=id!=='voice_recorder',startButton,stopButton
 const passive=id!=='voice_recorder'
 if(id==='microphone')$('body').insertAdjacentHTML('beforeend','<p>Use headphones to avoid feedback. Starts at low volume.</p>')
 if(id==='sound_meter')$('body').insertAdjacentHTML('beforeend','<p>Digital input level in dBFS. This is not calibrated environmental dB SPL.</p><meter id="meter" min="-90" max="0" style="width:100%"></meter>')
 function controls(){if(startButton){startButton.hidden=opening||!!stream?.active;stopButton.disabled=!opening&&!stream?.active}}
 function halt(){
  request++;opening=false;clearInterval(timer);timer=null
  if(rec&&rec.state==='recording')try{rec.stop()}catch(e){}
  if(stream)stream.getTracks().forEach(t=>t.stop())
  stream=null;if(ac){ac.close().catch(()=>{});ac=null}controls()
 }
 async function startSound(){
  if(!wanted||!toolForeground||opening||stream?.active)return
  let token=session,ticket=++request;opening=true;controls();notice('Opening microphone…')
  try{
   let received=await media({audio:{echoCancellation:false,noiseSuppression:false,autoGainControl:false}},true)
   if(ticket!==request||token!==session||!toolForeground||!wanted){received.getTracks().forEach(t=>t.stop());return}
   stream=received;opening=false;controls()
   for(let track of stream.getTracks())track.addEventListener('ended',()=>{if(stream===received){wanted=false;halt();notice('Microphone stopped','Tap Start to retry.')}})
   if(id==='voice_recorder'){
    rec=new MediaRecorder(stream);let recording=rec,chunks=[]
    recording.ondataavailable=e=>chunks.push(e.data)
    recording.onstop=()=>{if(token===session&&rec===recording){blob=new Blob(chunks,{type:recording.mimeType});play(blob)}}
    rec.start(1000);let begun=Date.now();timer=setInterval(()=>{if(toolForeground&&token===session){let n=Date.now()-begun;dial($('viz'),n%60000/60000,clockLabel(n).slice(0,8),'Recording',1)}},180);notice('Recording');return
   }
   ac=new AudioContext();ac.resume().catch(()=>{});let src=ac.createMediaStreamSource(stream)
   if(id==='microphone'){let g=ac.createGain();g.gain.value=.12;src.connect(g);g.connect(ac.destination);notice('Monitoring');return}
 let analyser=ac.createAnalyser();analyser.fftSize=4096;src.connect(analyser)
 let values=new Float32Array(4096)
 timer=setInterval(()=>{
 if(!toolForeground||token!==session||!stream?.active)return;
 analyser.getFloatTimeDomainData(values);let rms=Math.sqrt(values.reduce((s,v)=>s+v*v,0)/values.length)
 if(id==='sound_meter'){let db=20*Math.log10(Math.max(.00001,rms));$('meter').value=db;dial($('viz'),Math.max(0,(90+db)/90),db< -60?'Quiet':db< -30?'Moderate':db< -6?'Loud':'Near limit','Microphone level',db> -6?1:0);notice(db.toFixed(1)+' dBFS');return}
 if(rms<.008){dial($('viz'),0,'—','Play a note');return notice('Awaiting a steady note')}
 let best=0,lag=0,prev=0
 for(let i=Math.floor(ac.sampleRate/1200);i<Math.min(1800,ac.sampleRate/40);i++){
 let sum=0,power=0;for(let j=0;j<2048;j+=2){let a=values[j],b=values[j+i];sum+=2*a*b;power+=a*a+b*b}
 let score=sum/power;if(score>best){best=score;lag=i}if(prev>.9&&score<prev)break;prev=score
 }
 if(best<.65)return notice('Unclear pitch')
 let f=ac.sampleRate/lag,n=69+12*Math.log2(f/440),m=Math.round(n)
 let cents=Math.round((n-m)*100);dial($('viz'),(cents+50)/100,'C C♯ D D♯ E F F♯ G G♯ A A♯ B'.split(' ')[m%12]+(Math.floor(m/12)-1),Math.abs(cents)<5?'In tune':cents<0?'Tune up ↑':'Tune down ↓')
 notice('C C♯ D D♯ E F F♯ G G♯ A A♯ B'.split(' ')[m%12]+(Math.floor(m/12)-1),f.toFixed(1)+' Hz · '+Math.round((n-m)*100)+' cents')
 },150)
  }catch(e){if(ticket!==request||token!==session)return;wanted=false;halt();notice(e.name==='NotAllowedError'?'Microphone access denied':'Microphone unavailable','Tap Start to retry.')}
 }
 startButton=button('Start',()=>{wanted=true;return startSound()});startButton.id='micStart'
 stopButton=button('Stop',()=>{wanted=false;halt();audio.pause();if($('viz'))dial($('viz'),0,'',rec?'Recording stopped':'Stopped');notice(rec?'Tap play to listen':'Stopped')})
 cleanup.push(()=>{wanted=false;halt()});onLive(()=>{if(!passive)wanted=false;halt();audio.pause();if(wanted)notice('Microphone paused')},()=>{if(passive)return startSound()})
 controls();if(passive)startOnEntry(startSound)
 if(id==='voice_recorder')button('Save',()=>{if(!blob){notice("Record a clip first");return}if(blob)writeFile(blob.type.includes('mp4')?'recording.m4a':'recording.webm',blob.type.split(';')[0],blob)})
}

