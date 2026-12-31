
let lastGPS=null
function positionUpdate(lat,lon,accuracy,speed,alt){
 if(!window.current||current.category!=="Outdoors"||!toolForeground||live.gpsWanted===false||![lat,lon,accuracy].every(Number.isFinite)||Math.abs(lat)>90||Math.abs(lon)>180||accuracy<0)return
 let id=current.id,a=lastGPS,r=Math.PI/180,point=lat.toFixed(6)+', '+lon.toFixed(6),precise=accuracy<=30
 if(id==='path_tracker'){
  if(!precise){lastGPS=null;return notice(live.distance.toFixed(0)+' m','Waiting for a more accurate GPS fix (±'+Math.round(accuracy)+' m). Distance unchanged.')}
  if(!a){lastGPS={lat,lon};live.segment=(live.segment||0)+1;live.path.push([lat,lon,live.segment,accuracy]);pathPlot()}
  else{
   let d=12742000*Math.asin(Math.min(1,Math.sqrt(Math.sin((lat-a.lat)*r/2)**2+Math.cos(lat*r)*Math.cos(a.lat*r)*Math.sin((lon-a.lon)*r/2)**2)))
   if(d>Math.max(3,accuracy/2)){live.distance+=d;live.path.push([lat,lon,live.segment,accuracy]);lastGPS={lat,lon};pathPlot()}
  }
  if(live.path.length>=20000){live.gpsWanted=false;lastGPS=null;N.action('gps_stop','');$('gpsStart').disabled=true;$('gpsStop').disabled=true;notice('Track full','Export the '+live.path.length+' points or Reset track to begin again.');return}
 }else if(id==='gps_speedometer'){
  let now=performance.now(),reliable=accuracy<=30&&Number.isFinite(speed)&&speed>=0&&speed<=400
  if(reliable){
   live.peak=Math.max(live.peak,speed)
   if(a&&a.time!=null){let dt=(now-a.time)/1000
    if(dt>0&&dt<=15){live.tripSeconds+=dt
     if(speed>=2&&a.speed>=2){live.movingSeconds+=dt;live.distance+=(a.speed+speed)*dt/7.2}
    }
   }
   lastGPS={lat,lon,time:now,speed};live.speed=speed
  }else {lastGPS=null;live.speed=null}
  const mph=$('speedUnits').value==='mph',factor=mph?.621371:1,unit=mph?'mph':'km/h',dunit=mph?'mi':'km'
  dial($('viz'),live.speed==null?0:live.speed/160,live.speed==null?'—':Math.round(live.speed*factor)+' '+unit,'Current speed')
  $('tripDistance').textContent=(live.distance/1000*factor).toFixed(3)+' '+dunit
  $('tripPeak').textContent=(live.peak*factor).toFixed(1)+' '+unit
  $('tripAverage').textContent=(live.movingSeconds?live.distance/live.movingSeconds*3.6*factor:0).toFixed(1)+' '+unit
  $('tripTime').textContent=clockLabel(live.tripSeconds*1000).slice(0,8)
  $('gpsStart').hidden=true;return notice(live.speed==null?'Waiting for reliable speed':(live.speed*factor).toFixed(1)+' '+unit,point+' · ±'+Math.round(accuracy)+' m · Trip distance estimated only from reliable speed fixes while this tool is visible.')
 }else lastGPS={lat,lon}
 if($('gpsStart'))$('gpsStart').hidden=true
 notice(id==='gps_speedometer'?(speed==null?'Waiting for speed':speed.toFixed(1)+' km/h'):id==='path_tracker'?live.distance.toFixed(0)+' m':point,point+'   ±'+Math.round(accuracy)+' m'+(alt!=null?'\nAltitude '+alt.toFixed(1)+' m':'')+(id==='path_tracker'?' · Segment '+live.segment:''))
}
function extra(t){
 let id=t.id,act=(op,arg='')=>N.action(op,arg)
 notice('Ready')
 if(dailyTool(id))return
 if(id==='horizontal_length')return horizontalTool()
 if(t.category==='Camera')return cameraTool(id)
 if(t.category==='Connect')return connectTool(id)
 if(t.category==='Sound'&&!id.includes('speech'))return soundTool(id)
 if(['sensor_inventory','device_info','wifi_signal','mobile_signal','network_speed'].includes(id)){
 if(!N.info)return
 let last,when
 function read(){
  let s=N.info(id);if(id!=='network_speed'){notice(s);return}
  let a=String(s).split(',').map(Number),now=performance.now()
  if(a.length!==2||a.some(n=>!Number.isFinite(n)||n<0)){last=null;dial($('viz'),0,'—','Unavailable');return notice('Traffic counters unavailable','Android did not supply valid device traffic statistics.')}
  if(!last||a.some((n,i)=>n<last[i])||now<=when){last=a;when=now;dial($('viz'),0,'—','Measuring traffic');return notice('Measuring traffic…','Current device traffic, not an internet speed test.')}
  let [down,up]=a.map((n,i)=>(n-last[i])*.008/(now-when));last=a;when=now;dial($('viz'),down/100,down.toFixed(2),'Mbps down');notice(down.toFixed(3)+' Mbps down',up.toFixed(3)+' Mbps up · current device traffic')
 }
 if(['wifi_signal','mobile_signal','network_speed'].includes(id)){let timer;let start=()=>{if(!timer&&toolForeground){read();timer=setInterval(read,1000)}},stop=()=>{clearInterval(timer);timer=null;last=null};onLive(stop,start);cleanup.push(stop);start()}else read();return
 }
 if(t.category==='Outdoors'){
 if(id.includes('estimate')){
 html('<p>On level ground, enter the angle above or below the horizon. Use Inclinometer for a separate reading. Estimates assume a level base.</p>')
 let hint=$('body').innerHTML
 if(id==='height_estimate')formula(['Distance m,Elevation °,Eye height m=1.6',(d,a,h)=>a>-90&&a<90?h+d*Math.tan(a*pi/180):NaN,'m'])
 else formula(['Eye height m=1.6,Downward angle °',(h,a)=>a>0&&a<90?h/Math.tan(a*pi/180):NaN,'m'])
 $('body').insertAdjacentHTML('afterbegin',hint);return}
 lastGPS=null;live.distance=0;live.path=[];live.gpsWanted=true;live.segment=0
 if(id==='gps_camera')cameraTool(id)
 let gpsStart=button('Start / retry GPS',()=>{if(!live.gpsWanted)lastGPS=null;live.gpsWanted=true;gpsStop.disabled=false;act('gps')});gpsStart.id='gpsStart'
 let gpsStop=button('Stop GPS',()=>{live.gpsWanted=false;lastGPS=null;if(id==='gps_speedometer'){live.speed=null;dial($('viz'),0,'—','GPS stopped')}act('gps_stop');gpsStart.hidden=false;gpsStop.disabled=true;notice(id==='path_tracker'?live.distance.toFixed(0)+' m':'GPS stopped',id==='path_tracker'?'Track paused. Resume to begin a new segment.':'Tap Start / retry GPS to resume.')});gpsStop.id='gpsStop'
 startOnEntry(()=>{if(live.gpsWanted&&toolForeground)act('gps')});onLive(()=>{lastGPS=null;if(id==='gps_speedometer'){live.speed=null;dial($('viz'),0,'—','GPS paused')}},()=>{if(live.gpsWanted){gpsStart.hidden=false;notice(id==='path_tracker'?live.distance.toFixed(0)+' m':'Waiting for GPS','Waiting for a fresh location fix.')}})
 if(id==='gps_speedometer'){
  live.peak=live.tripSeconds=live.movingSeconds=0;live.speed=null
  $('body').insertAdjacentHTML('beforeend','<label>Speed units<select id="speedUnits"><option value="kmh">km/h · km</option><option value="mph">mph · miles</option></select></label><div class="tripStats"><div>Trip distance<strong id="tripDistance">0.000 km</strong></div><div>Peak speed<strong id="tripPeak">0.0 km/h</strong></div><div>Moving average<strong id="tripAverage">0.0 km/h</strong></div><div>Tracked time<strong id="tripTime">00:00:00</strong></div></div><p>Trip readings pause in the background. They are estimates, not certified vehicle instruments.</p>')
  $('speedUnits').onchange=()=>{let mph=$('speedUnits').value==='mph',f=mph?.621371:1,u=mph?'mph':'km/h';$('tripDistance').textContent=(live.distance/1000*f).toFixed(3)+(mph?' mi':' km');$('tripPeak').textContent=(live.peak*f).toFixed(1)+' '+u;$('tripAverage').textContent=(live.movingSeconds?live.distance/live.movingSeconds*3.6*f:0).toFixed(1)+' '+u;if(live.speed!=null&&lastGPS){dial($('viz'),live.speed/160,Math.round(live.speed*f)+' '+u,'Current speed');notice((live.speed*f).toFixed(1)+' '+u,'Trip readings are estimates.')}}
  button('Reset trip',()=>{live.distance=live.peak=live.tripSeconds=live.movingSeconds=0;live.speed=null;lastGPS=null;$('speedUnits').onchange();$('tripTime').textContent='00:00:00';dial($('viz'),0,'—','Waiting for a fresh fix');notice('Trip reset')})
  button('Export trip summary',()=>{writeFile('trip.csv','text/csv',new Blob(['distance_m,peak_kmh,moving_seconds,tracked_seconds,moving_average_kmh\n'+[live.distance,live.peak,live.movingSeconds,live.tripSeconds,live.movingSeconds?live.distance/live.movingSeconds*3.6:0].join(',')]))})
 }
 if(id==='path_tracker'){
  button('Reset track',()=>{if(live.path.length&&!confirm('Clear the current in-memory track? Export it first if needed.'))return;live.distance=0;live.path=[];live.segment=0;lastGPS=null;gpsStart.disabled=false;gpsStart.hidden=false;dial($('viz'),0,'','Waiting for a route');notice('0 m','Fresh track; GPS resumes on Start if stopped.')})
  button('Export CSV',()=>{if(!live.path.length)throw Error('No track points yet');writeFile('track.csv','text/csv',new Blob(['latitude,longitude,segment,accuracy_m\n'+live.path.join('\n')]))})
 }
 return
 }
 if(id==='ir_remote'){
 html('<p>Samsung TV · 38 kHz NEC. Requires a phone with an IR emitter.</p><input id="code" placeholder="8 hex digits in transmission order">')
 for(let [name,value] of Object.entries({'Power':'E0E040BF','Vol +':'E0E0E01F','Vol −':'E0E0D02F','Mute':'E0E0F00F','CH +':'E0E048B7','CH −':'E0E008F7','Send code':''}))button(name,()=>{let c=value||$('code').value;if(!/^[a-f0-9]{8}$/i.test(c))throw Error('Enter eight hex digits');act('ir',c)})
 return}
 if(id==='bluetooth_controller'){html('<p>Paired Bluetooth Classic serial devices (SPP)</p><input id="address" placeholder="Device MAC address"><input id="command" placeholder="Command">');startOnEntry(()=>act('bt'));button('List paired',()=>act('bt'));button('Send',()=>act('bt',$('address').value+$('command').value));return}
 if(id==='whatsapp_storage_cleaner'){
  html('<p>Review WhatsApp media, protect important items, choose exact duplicates or large/old files and keep verified undo copies. Only explicitly granted Android media folders are accessed. No chat databases, backups or uploads.</p>');
  button('Open WhatsApp storage cleaner',()=>N.action?.('whatsapp_cleaner',''));
  startOnEntry(()=>N.action?.('whatsapp_cleaner',''));notice('Local storage cleaner','Select and preview files before any removal.');return
 }
 if(id==='select_text_on_screen'){
  html('<p>Select text or an image directly from the current app. Enable the dedicated Smart Select accessibility service once in Android Settings; then open the Smart Select / Select Text shortcut from EdgeSwitch while the desired app is visible. Your capture is local and one-shot. Secure screens cannot be captured. The result screenshot toggle only affects Smart Select itself.</p>');
  button('Set up or select this screen',()=>N.action?.('smart_select',''));notice('Smart Select','Drag a rectangle, adjust its handles, then Read text, Copy, Save or Share. Offline English OCR.');return
 }
 if(id==='screen_recorder'){html('<p>Capture the screen without audio. Android will ask before each recording. Stop using the notification or system capture controls.</p>');button('Record screen',()=>act('capture'));button('Stop recording',()=>act('end'));return}
 if(t.category==='Device')return filesTool(id)
 if(id==='speech_to_text'){button('Dictate',()=>act('listen'));return}
 if(id==='bmi'){formula(['Mass kg,Height cm',(w,h)=>w/(h/100)**2,'kg/m²']);return}
 if(id==='day_counter'){html('<label>From<input type="date" id="start"></label><label>Until<input type="date" id="end"></label>');let n=new Date(),today=[n.getFullYear(),String(n.getMonth()+1).padStart(2,'0'),String(n.getDate()).padStart(2,'0')].join('-');$('start').value=$('end').value=today;$('body').onchange=()=>{let d=($('end').valueAsNumber-$('start').valueAsNumber)/86400000;notice(Number.isFinite(d)?fmt(d)+' days':'Choose both dates',d<0?'End is before start':'Calendar days between the dates')};$('body').onchange();return}
 if(id==='random_number'){html('<input type="number" id="min" value="1"><input type="number" id="max" value="100">');button('Draw',()=>{let a=ceil(+$('min').value),b=Math.floor(+$('max').value);if(!Number.isSafeInteger(a)||!Number.isSafeInteger(b)||b<a||b-a>=4294967296||!$('min').value||!$('max').value)return notice('Check limits','Use whole numbers with a range below 4,294,967,297.');let n=b-a+1,limit=Math.floor(4294967296/n)*n,r=new Uint32Array(1);do{crypto.getRandomValues(r)}while(r[0]>=limit);notice(a+r[0]%n)});return}
 if(id==='counter'||id==='rpm_meter'){
 let count=0,start=0;notice(id==='counter'?0:'Tap once per revolution')
 button(id==='counter'?'+ 1':'Tap',()=>{if(!count)start=performance.now();count++;notice(id==='counter'?count:count>1?fmt(60000*(count-1)/(performance.now()-start))+' rpm':'Tap again')});if(id==='counter')button('− 1',()=>notice(--count));button('Reset',()=>{count=0;notice(0)});return}
 if(id==='calculator'){
 html('<label>Expression<input id="val" type="text" inputmode="decimal" maxlength="80" autocomplete="off" spellcheck="false" placeholder="0"></label><div class="keys"></div><p>% means divide by 100. Use × and ÷ for multiplication and division.</p>');let field=$('val'),done=false
 function evaluate(){
  let src=field.value.trim().replace(/×/g,'*').replace(/÷/g,'/').replace(/−/g,'-').replace(/\s+/g,'');if(!src)return notice('Enter an expression')
  let i=0
  try{
   function atom(){if(src[i]==='+'||src[i]==='-'){let sign=src[i++];return sign==='-'?-atom():atom()}let v;if(src[i]==='('){i++;v=sum();if(src[i++]!==')')throw Error('Missing )')}else{let m=src.slice(i).match(/^(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?/i);if(!m)throw Error('Check expression');i+=m[0].length;v=Number(m[0])}while(src[i]==='%'){i++;v/=100}return v}
   function product(){let v=atom();while(['*','/'].includes(src[i]))v=src[i++]==='*'?v*atom():v/atom();return v}
   function sum(){let v=product();while(['+','-'].includes(src[i]))v=src[i++]==='+'?v+product():v-product();return v}
   let v=sum();if(i!==src.length||!Number.isFinite(v))throw Error('Check expression or division by zero')
   let answer=field.value.trim()+' = '+fmt(v);notice(answer);field.value=fmt(v);done=true;$('body').dispatchEvent(new CustomEvent('calculated',{detail:answer}))
  }catch(e){notice('Check expression',e.message);done=false}
 }
 function key(k){
  if(k==='C'){field.value='';done=false;notice('Ready');return}
  if(k==='⌫'){field.value=field.value.slice(0,-1);done=false;notice('Ready');return}
  if(k==='=')return evaluate()
  if(done&&/^[0-9.(]$/.test(k))field.value=''
  if(field.value.length<80)field.value+=k;done=false;notice('Ready')
 }
 field.oninput=()=>{done=false;notice('Ready')};field.onkeydown=e=>{if(e.key==='Enter'||e.key==='Escape'){e.preventDefault();key(e.key==='Enter'?'=':'C')}}
 for(let k of '7 8 9 ÷ 4 5 6 × 1 2 3 − 0 . = + C ⌫ ( ) %'.split(' '))document.querySelector('.keys').append(button(k,()=>key(k)))
 return}
 if(id==='stopwatch'||id==='countdown_timer'){
 let timer=id==='countdown_timer',start=null,elapsed=0,goal=timer?60000:0,laps=[],job=null,completed=false,previousLap=0
 if(timer)html('<label>Seconds · pauses when you leave this screen<input id="secs" type="number" min="1" max="86400" value="60"></label>')
 const now=()=>performance.now(),duration=()=>elapsed+(start===null?0:now()-start)
 function interval(){if(job===null)job=setInterval(tick,100)}
 function stopInterval(){clearInterval(job);job=null}
 function selected(){let n=+$('secs').value;return Number.isFinite(n)&&n>=1&&n<=86400?n*1000:0}
 function sync(){if(timer)$('secs').disabled=start!==null||elapsed>0&&!completed;btn.textContent=start!==null?'Pause':elapsed>0&&!completed?'Resume':'Start'}
 function tick(){
  let n=duration(),v=timer?goal-n:n
  if(timer&&start!==null&&v<=0){start=null;elapsed=goal;completed=true;stopInterval();sync();if(toolForeground)beep(880,.6);notice('Time up','Reset or Start to run another countdown.');return}
  notice(clockLabel(Math.max(0,v)),laps.join('\n'))
 }
 function pause(){if(start!==null){elapsed+=now()-start;start=null;stopInterval();sync();tick()}}
 let btn=button('Start',()=>{if(start!==null){pause();return}if(timer&&(completed||!elapsed)){goal=selected();if(!goal)throw Error('Enter 1–86400 seconds');elapsed=0;completed=false}start=now();sync();interval();tick()})
 if(!timer)button('Lap',()=>{if(start!==null){let n=duration();laps.unshift('Lap '+(laps.length+1)+' · '+clockLabel(n-previousLap)+' · Total '+clockLabel(n));previousLap=n;tick()}})
 button('Reset',()=>{start=null;elapsed=0;completed=false;previousLap=0;laps=[];stopInterval();if(timer)goal=selected();sync();tick()})
 if(timer)$('secs').oninput=()=>{if(start===null&&(!elapsed||completed)){elapsed=0;completed=false;goal=selected();sync();if(goal)tick();else notice('Enter 1–86400 seconds')}}
 if(!timer)button('Export laps',()=>{if(!laps.length)return notice('No laps yet');writeFile('laps.txt','text/plain',new Blob([laps.slice().reverse().join('\n')],{type:'text/plain'}))})
 cleanup.push(stopInterval);onLive(pause,()=>{});sync();tick();return}
 if(id==='paint'||id==='scribble_pad'){
 html('<canvas width="800" height="900" style="touch-action:none"></canvas><div class="row"><label>Ink<input type="color" id="ink" value="#172a3d"></label><label>Width<input type="range" id="width" min="1" max="80" value="6"></label></div>')
 let c=document.querySelector('canvas'),ctx=c.getContext('2d'),strokes=[],redo=[],active=null,erase=false
 function redraw(){ctx.fillStyle='white';ctx.fillRect(0,0,800,900);ctx.lineCap='round';ctx.lineJoin='round';for(let s of strokes){ctx.strokeStyle=s.color;ctx.fillStyle=s.color;ctx.lineWidth=s.width;ctx.beginPath();ctx.arc(s.points[0][0],s.points[0][1],s.width/2,0,Math.PI*2);ctx.fill();ctx.beginPath();ctx.moveTo(...s.points[0]);for(let p of s.points.slice(1))ctx.lineTo(...p);ctx.stroke()}}
 function point(e){let r=c.getBoundingClientRect();return [Math.max(0,Math.min(800,(e.clientX-r.x)*800/r.width)),Math.max(0,Math.min(900,(e.clientY-r.y)*900/r.height))]}
 redraw();c.onpointerdown=e=>{if(active||strokes.length>=400){if(strokes.length>=400)notice('Drawing limit reached','Save or undo a stroke first.');return}c.setPointerCapture(e.pointerId);active={color:erase?'#ffffff':$('ink').value,width:+$('width').value,points:[point(e)]};strokes.push(active);redo=[];redraw()}
 c.onpointermove=e=>{if(!active||!c.hasPointerCapture(e.pointerId)||active.points.length>=3000)return;let p=point(e),last=active.points[active.points.length-1];if(Math.hypot(p[0]-last[0],p[1]-last[1])<1)return;active.points.push(p);ctx.beginPath();ctx.strokeStyle=active.color;ctx.lineWidth=active.width;ctx.moveTo(...last);ctx.lineTo(...p);ctx.stroke()}
 c.onpointerup=c.onpointercancel=c.onlostpointercapture=()=>{active=null}
 button('Eraser off',b=>{erase=!erase;b.textContent=erase?'Eraser on':'Eraser off'})
 button('Undo',()=>{if(active||!strokes.length)return;redo.push(strokes.pop());redraw()})
 button('Redo',()=>{if(active||!redo.length)return;strokes.push(redo.pop());redraw()})
 button('Clear',()=>{if(strokes.length&&!confirm('Clear this drawing?'))return;strokes=[];redo=[];active=null;redraw()})
 button('Save PNG',()=>{let token=session;c.toBlob(b=>{if(token===session&&toolForeground&&b)writeFile('drawing.png','image/png',b)})});return}
 html('<textarea id="entry" placeholder="Enter text"></textarea>')
 let e=$('entry')
 if(id==='notes'){e.value=localStorage.notes||'';e.oninput=()=>{localStorage.notes=e.value;notice('Saved on device')}}
 if(id==='checklist'){
 let list=JSON.parse(localStorage.list||'[]');e.style.height='66px'
 button('Add item',()=>{if(e.value.trim()){list.push([e.value,false]);e.value='';draw()}})
 button('Clear done',()=>{list=list.filter(a=>!a[1]);draw()})
 function draw(){document.querySelectorAll('.task').forEach(n=>n.remove());localStorage.list=JSON.stringify(list);list.forEach(a=>button((a[1]?'☑ ':'☐ ')+a[0],()=>{a[1]=!a[1];draw()}).className='task');notice(list.filter(a=>!a[1]).length+' remaining')}draw()
 }
 if(id==='text_to_speech'){button('Speak',()=>act('speech',e.value));button('Stop',()=>N.read(0))}
 if(id==='reminder')button('Set in calendar',()=>act('alarm',e.value))
 if(id==='morse_code'){
 let a='ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 ',b='.- -... -.-. -.. . ..-. --. .... .. .--- -.- .-.. -- -. --- .--. --.- .-. ... - ..- ...- .-- -..- -.-- --.. ----- .---- ..--- ...-- ....- ..... -.... --... ---.. ----. /'.split(' ')
 button('Encode',()=>notice(Array.from(e.value.toUpperCase(),c=>b[a.indexOf(c)]||'?').join(' ')))
 button('Decode',()=>notice(e.value.trim().split(/\s+/).map(c=>a[b.indexOf(c)]||'?').join('')))
 }
}

