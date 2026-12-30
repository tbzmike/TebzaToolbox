// Camera ray geometry, using Android's device-frame gravity vector.
// Android gravity/accelerometer points UP when stationary; the rear optical
// axis points along -Z, so gz/magnitude is sin(depression below horizontal).
// This is a calibrated single-ray estimate, not AR, LiDAR or a two-point ruler.
const GroundRange={
 angle(x,y,z){
  if(![x,y,z].every(Number.isFinite))return null
  let magnitude=Math.hypot(x,y,z)
  if(magnitude<8||magnitude>12)return null
  return Math.asin(Math.max(-1,Math.min(1,z/magnitude)))*180/Math.PI
 },
 stable(samples){
  if(samples.length<6||samples[samples.length-1].time-samples[0].time<350)return null
  let angles=samples.map(s=>s.angle),low=Math.min(...angles),high=Math.max(...angles)
  // Reject motion instead of displaying an apparently precise old reading.
  if(high-low>1.5)return null
  return angles.reduce((a,b)=>a+b,0)/angles.length
 },
 calibration(height,distance,rawAngle){
  if(![height,distance,rawAngle].every(Number.isFinite)||height<.1||height>20||distance<=0||rawAngle<8||rawAngle>85)return null
  let target=Math.atan2(height,distance)*180/Math.PI,offset=target-rawAngle
  return target>=8&&target<=85&&Math.abs(offset)<=7?offset:null
 },
 sensitivity(height,angle){let near=this.estimate(height,Math.min(85,angle+1)),far=this.estimate(height,Math.max(8,angle-1));return near!==null&&far!==null?[near,far]:null},
 estimate(height,angle){
  if(!Number.isFinite(height)||height<.1||height>20||!Number.isFinite(angle)||angle<8||angle>85)return null
  let distance=height/Math.tan(angle*Math.PI/180)
  return Number.isFinite(distance)&&distance>=0?distance:null
 }
}
if(typeof module==='object'&&module.exports)module.exports=GroundRange

function horizontalTool(){
 html('<div class="hlView" id="hlView"><video id="hlCamera" autoplay muted playsinline></video><div class="hlReticle" aria-hidden="true"></div><div class="hlReadout" aria-live="polite"><strong id="hlDistance">—</strong><span id="hlStatus">Opening rear camera…</span></div></div><div class="hlSetup"><label for="hlHeight">Camera height above ground (m)</label><input type="number" min="0.1" max="20" step="0.01" inputmode="decimal" id="hlHeight" placeholder="Measure first"></div><div class="row hlControls" id="hlControls"></div><details id="hlCalibration"><summary>Calibration and reading quality</summary><p>Measure a reference ground point with a tape on level ground. Aim steadily at it, then calibrate. Repeat after changing your case or camera.</p><label>Known horizontal distance (m)<input id="hlKnown" type="number" min="0.1" step="0.01" inputmode="decimal"></label><div class="row" id="hlCalControls"></div><p id="hlQuality"></p></details><p>Measure from the rear camera down to the same level, flat ground. Aim the crosshair at the ground point ahead; keep the phone still. This estimates forward horizontal distance, not object length or a two-point measurement. Slopes, lens alignment and inaccurate height affect results.</p>')
 let v=$('hlCamera'),height=$('hlHeight'),distance=$('hlDistance'),status=$('hlStatus'),view=$('hlView'),controls=$('hlControls')
 try{height.value=localStorage.getItem('horizontalCameraHeight')||''}catch{}
 let request=0,wanted=true,opening=false,stream=null,sensorActive=false,sensorMissing=false,samples=[],last=0,reading=null,watch=null,held=false,offset=0,rawAngle=null
 try{let o=Number(localStorage.getItem('horizontalAngleOffset'));if(Number.isFinite(o)&&Math.abs(o)<=7)offset=o}catch{}
 const currentHeight=()=>height.value.trim()===''?NaN:Number(height.value)
 function say(text,value='—',detail=''){
  status.textContent=text;distance.textContent=value;notice(value==='—'?text:value,detail||text)
 }
 function setControls(){
  start.hidden=!!stream||opening;start.textContent=held?'Measure again':'Start camera'
  hold.disabled=!stream||reading===null;stop.disabled=!stream&&!opening;calibrate.disabled=rawAngle===null||!stream;
  view.classList.toggle('hlValid',reading!==null&&!held)
 }
 function resetState(){samples=[];last=0;reading=null;rawAngle=null}
 function halt(){
  request++;opening=false;clearInterval(watch);watch=null
  if(stream){let s=stream;stream=null;s.getTracks().forEach(t=>t.stop())}
  v.srcObject=null
  if(sensorActive){sensorActive=false;N.read(0)}
  resetState();setControls()
 }
 function noReading(reason,detail){
  reading=null;rawAngle=null;say(reason,'—',detail);setControls()
 }
 function update(){
  if(!stream||!sensorActive||!toolForeground)return
  if(sensorMissing){noReading('Orientation sensor unavailable','Requires a gravity sensor or accelerometer.');return}
  let now=performance.now()
  if(!last||now-last>500){samples=[];noReading('Waiting for orientation sensor');return}
  let h=currentHeight(),raw=GroundRange.stable(samples),a=raw===null?null:raw+offset
  if(!Number.isFinite(h)||h<.1||h>20){noReading('Set measured camera height (0.1–20 m)');return}
  if(a===null){noReading('Hold the phone still');return}
  if(a<8){noReading('Aim farther down toward the ground','Near the horizon, angle errors make estimates unreliable.');return}
  if(a>85){noReading('Aim farther forward','Point slightly ahead instead of directly below the phone.');return}
  let d=GroundRange.estimate(h,a)
  if(d===null){noReading('Cannot estimate distance');return}
  rawAngle=raw;reading={distance:d,height:h,angle:a}
  let range=GroundRange.sensitivity(h,a);$('hlQuality').textContent='Raw '+raw.toFixed(1)+'° · offset '+offset.toFixed(2)+'°'+(range?' · A 1° angle change gives '+range.map(x=>x.toFixed(2)).join('–')+' m.':'')+' This is sensitivity, not certified accuracy.'
  let value=(d>=10?d.toFixed(1):d.toFixed(2))+' m'
  say('Estimated ground distance · '+a.toFixed(1)+'° down',value,'≈ '+(d*3.28084).toFixed(1)+' ft | camera height '+h+' m | level ground only')
  setControls()
 }
 // Called by the native bridge ONLY while selected mode 309 is active.
 window.horizontalSample=(x,y,z)=>{
  if(!sensorActive||!stream||current?.id!=='horizontal_length'||!toolForeground)return
  let a=GroundRange.angle(x,y,z),now=performance.now()
  last=now
  if(a===null){samples=[];noReading('Keep the phone still');return}
  samples.push({angle:a,time:now});samples=samples.filter(s=>now-s.time<=650).slice(-12);update()
 }
 window.horizontalUnavailable=()=>{
  if(current?.id!=='horizontal_length'||!sensorActive)return
  sensorMissing=true;noReading('Orientation sensor unavailable','Requires gravity or accelerometer hardware.')
 }
 async function begin(){
  if(!wanted||opening||stream||!toolForeground)return
  let t=++request,token=session;opening=true;held=false;resetState();setControls();say('Opening rear camera…')
  try{
   let s=await media({video:{facingMode:{exact:'environment'},width:{ideal:1280},height:{ideal:720}}},true)
   if(t!==request||token!==session||!wanted||!toolForeground){s.getTracks().forEach(a=>a.stop());return}
   if(s.getVideoTracks()[0]?.getSettings()?.facingMode==='user'){s.getTracks().forEach(a=>a.stop());throw Error('Rear camera required')}
   stream=s;v.srcObject=s;await v.play()
   if(t!==request||token!==session||!wanted||!toolForeground)return
   for(let track of s.getTracks())track.addEventListener('ended',()=>{if(stream===s){wanted=false;halt();say('Camera stopped. Start to retry.')}})
   opening=false;sensorActive=true;sensorMissing=false;resetState()
   // Register only now, after the rear camera is active.
   N.read(309);watch=setInterval(update,250);setControls();say('Waiting for orientation sensor')
  }catch(e){if(t!==request||token!==session)return;wanted=false;halt();say(e.name==='NotAllowedError'?'Camera access denied. Start to retry.':'Rear camera unavailable. Start to retry.')}
 }
 function saveHeight(){
  let h=currentHeight();try{if(Number.isFinite(h)&&h>=.1&&h<=20)localStorage.setItem('horizontalCameraHeight',String(h));else localStorage.removeItem('horizontalCameraHeight')}catch{}
  if(stream)update();else if(!held)say('Start camera to measure')
 }
 height.addEventListener('input',saveHeight)
 let calibrate=button('Calibrate reference',()=>{let n=$('hlKnown').valueAsNumber,o=GroundRange.calibration(currentHeight(),n,rawAngle);if(o===null){notice('Check reference','Use a measured level-ground reference and stable camera angle. Offset must be within 7° of zero.');return}offset=o;try{localStorage.setItem('horizontalAngleOffset',String(offset))}catch{}update()}),resetCal=button('Reset calibration',()=>{offset=0;try{localStorage.removeItem('horizontalAngleOffset')}catch{}if(stream)update();$('hlQuality').textContent='Calibration reset. Measure again for quality diagnostics.'});$('hlCalControls').append(calibrate,resetCal)
 let start=button('Start camera',()=>{wanted=true;return begin()}),hold=button('Hold reading',()=>{
  if(!reading)return
  let r=reading,value=(r.distance>=10?r.distance.toFixed(1):r.distance.toFixed(2))+' m'
  wanted=false;held=true;halt();say('Held estimate · '+r.angle.toFixed(1)+'° down',value,'≈ '+(r.distance*3.28084).toFixed(1)+' ft | camera height '+r.height+' m | level ground only');setControls()
 }),stop=button('Stop',()=>{wanted=false;held=false;halt();say('Stopped. Start to measure again.')})
 start.id='hlStart';hold.id='hlHold';stop.id='hlStop';[start,hold,stop].forEach(b=>controls.appendChild(b))
 cleanup.push(()=>{wanted=false;halt();window.horizontalSample=()=>{};window.horizontalUnavailable=()=>{}})
 onLive(()=>{halt();if(wanted)say('Camera paused')},()=>{if(wanted)return begin()})
 setControls();startOnEntry(begin)
}
