
let lastGPS=null
function positionUpdate(lat,lon,accuracy,speed,alt){
 if(!window.current||current.category!=="Outdoors")return
 let a=lastGPS,r=Math.PI/180
 if(a&&current.id==='path_tracker'&&accuracy<=30){
 let d=12742000*Math.asin(Math.sqrt(Math.sin((lat-a.lat)*r/2)**2+Math.cos(lat*r)*Math.cos(a.lat*r)*Math.sin((lon-a.lon)*r/2)**2))
 if(d>Math.max(3,accuracy/2)){live.distance+=d;live.path.push([lat,lon]);lastGPS={lat,lon}}
 }else if(accuracy<=30||current.id!=='path_tracker')lastGPS={lat,lon}
 if(current.id==='path_tracker'){if(!live.path.length&&accuracy<=30)live.path.push([lat,lon]);pathPlot()}
 if(current.id==='gps_speedometer')dial($('viz'),speed/160,speed===null?'—':Math.round(speed)+' km/h','Current speed')
 let point=lat.toFixed(6)+', '+lon.toFixed(6)
 notice(current.id==='gps_speedometer'?(speed==null?'Waiting for speed':speed.toFixed(1)+' km/h'):current.id==='path_tracker'?live.distance.toFixed(0)+' m':point,point+'   ±'+Math.round(accuracy)+' m'+(alt!=null?'\nAltitude '+alt.toFixed(1)+' m':''))
}
function extra(t){
 let id=t.id,act=(op,arg='')=>N.action(op,arg)
 notice('Ready')
 if(t.category==='Camera')return cameraTool(id)
 if(t.category==='Connect')return connectTool(id)
 if(t.category==='Sound'&&!id.includes('speech'))return soundTool(id)
 if(['sensor_inventory','device_info','wifi_signal','mobile_signal','network_speed'].includes(id)){
 if(!N.info)return
 let last,when
 function read(){let s=N.info(id);if(id==='network_speed'){let a=s.split(',').map(Number),now=performance.now();if(last)dial($('viz'),(a[0]-last[0])*.008/(now-when)/100,((a[0]-last[0])*.008/(now-when)).toFixed(2),'Mbps down'),notice(((a[0]-last[0])*0.008/(now-when)).toFixed(3)+' Mbps down',((a[1]-last[1])*0.008/(now-when)).toFixed(3)+' Mbps up · current device traffic');last=a;when=now}else notice(s)}
 read();if(['wifi_signal','mobile_signal','network_speed'].includes(id)){let timer;let start=()=>{if(!timer&&toolForeground){read();timer=setInterval(read,1000)}},stop=()=>{clearInterval(timer);timer=null;last=null};onLive(stop,start);cleanup.push(stop);start()}return
 }
 if(t.category==='Outdoors'){
 if(id.includes('estimate')){
 html('<p>On level ground, enter the angle above or below the horizon. Use Inclinometer for a separate reading. Estimates assume a level base.</p>')
 let hint=$('body').innerHTML
 if(id==='height_estimate')formula(['Distance m,Elevation °,Eye height m=1.6',(d,a,h)=>a<90?h+d*Math.tan(a*pi/180):NaN,'m'])
 else formula(['Eye height m=1.6,Downward angle °',(h,a)=>a>0&&a<90?h/Math.tan(a*pi/180):NaN,'m'])
 $('body').insertAdjacentHTML('afterbegin',hint);return}
 lastGPS=null;live.distance=0;live.path=[]
 if(id==='gps_camera')cameraTool(id)
 let gpsWanted=true;let gpsStart=button('Start GPS',()=>{gpsWanted=true;act('gps')});gpsStart.id='gpsStart';button('Stop GPS',()=>{gpsWanted=false;act('gps_stop');notice('GPS stopped')});startOnEntry(()=>{if(gpsWanted&&toolForeground)act('gps')});onLive(()=>{},()=>{});
 if(id==='path_tracker')button('Export CSV',()=>writeFile('track.csv','text/csv',new Blob(['latitude,longitude\n'+live.path.join('\n')])))
 return
 }
 if(id==='ir_remote'){
 html('<p>Samsung TV · 38 kHz NEC. Requires a phone with an IR emitter.</p><input id="code" placeholder="8 hex digits in transmission order">')
 for(let [name,value] of Object.entries({'Power':'E0E040BF','Vol +':'E0E0E01F','Vol −':'E0E0D02F','Mute':'E0E0F00F','CH +':'E0E048B7','CH −':'E0E008F7','Send code':''}))button(name,()=>{let c=value||$('code').value;if(!/^[a-f0-9]{8}$/i.test(c))throw Error('Enter eight hex digits');act('ir',c)})
 return}
 if(id==='bluetooth_controller'){html('<p>Paired Bluetooth Classic serial devices (SPP)</p><input id="address" placeholder="Device MAC address"><input id="command" placeholder="Command">');startOnEntry(()=>act('bt'));button('List paired',()=>act('bt'));button('Send',()=>act('bt',$('address').value+$('command').value));return}
 if(id==='screen_recorder'){html('<p>Capture the screen without audio. Android will ask before each recording. Stop using the notification or system capture controls.</p>');button('Record screen',()=>act('capture'));button('Stop recording',()=>act('end'));return}
 if(t.category==='Device')return filesTool(id)
 if(id==='speech_to_text'){button('Dictate',()=>act('listen'));return}
 if(id==='bmi'){formula(['Mass kg,Height cm',(w,h)=>w/(h/100)**2,'kg/m²']);return}
 if(id==='day_counter'){html('<label>From<input type="date" id="start"></label><label>Until<input type="date" id="end"></label>');$('body').onchange=()=>notice(fmt(($('end').valueAsNumber-$('start').valueAsNumber)/86400000)+' days');return}
 if(id==='random_number'){html('<input type="number" id="min" value="1"><input type="number" id="max" value="100">');button('Draw',()=>{let a=ceil(+$('min').value),b=Math.floor(+$('max').value);notice(b>=a?Math.floor(a+Math.random()*(b-a+1)):'Check limits')});return}
 if(id==='counter'||id==='rpm_meter'){
 let count=0,start=0;notice(id==='counter'?0:'Tap once per revolution')
 button(id==='counter'?'+ 1':'Tap',()=>{if(!count)start=performance.now();count++;notice(id==='counter'?count:count>1?fmt(60000*(count-1)/(performance.now()-start))+' rpm':'Tap again')});if(id==='counter')button('− 1',()=>notice(--count));button('Reset',()=>{count=0;notice(0)});return}
 if(id==='calculator'){
 html('<input id="val" readonly><div class="keys"></div>');let field=$('val')
 for(let k of '7 8 9 ÷ 4 5 6 × 1 2 3 − 0 . = + C ⌫ ( )'.split(' ')){
 let b=button(k,()=>{if(k==='C')field.value='';else if(k==='⌫')field.value=field.value.slice(0,-1);else if(k==='='){
 let src=field.value.replace(/×/g,'*').replace(/÷/g,'/').replace(/−/g,'-'),i=0
 function atom(){if(src[i]==='-'){i++;return -atom()}if(src[i]==='('){i++;let a=sum();if(src[i++]!==')')throw Error('Missing )');return a}let m=src.slice(i).match(/^(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?/);if(!m)throw Error('Check expression');i+=m[0].length;return Number(m[0])}
 function product(){let v=atom();while(['*','/'].includes(src[i]))v=src[i++]==='*'?v*atom():v/atom();return v}
 function sum(){let v=product();while(['+','-'].includes(src[i]))v=src[i++]==='+'?v+product():v-product();return v}
 let v=sum();if(i!==src.length||!Number.isFinite(v))throw Error('Check expression');notice(field.value+' = '+fmt(v));field.value=fmt(v)
 }else if(field.value.length<80)field.value+=k})
 document.querySelector('.keys').append(b)
 }return}
 if(id==='stopwatch'||id==='countdown_timer'){
 let timer=id==='countdown_timer',start=0,elapsed=0,goal=0,laps=[]
 if(timer)html('<label>Seconds · keep open<input id="secs" type="number" value="60"></label>')
 function tick(){let n=elapsed+(start?Date.now()-start:0),v=timer?goal-n:n;if(timer&&start&&v<=0){start=0;elapsed=0;btn.textContent='Start';beep(880,.6);notice('Time up');return}notice(clockLabel(Math.max(0,v)),laps.join('\n'))}
 let btn=button('Start',b=>{if(start){elapsed+=Date.now()-start;start=0;b.textContent='Resume'}else{if(timer&&!elapsed){goal=+$('secs').value*1000;if(!(goal>0))throw Error('Enter a positive duration')}start=Date.now();b.textContent='Pause'}tick()})
 if(!timer)button('Lap',()=>{if(start)laps.unshift($('answer').textContent)})
 button('Reset',()=>{start=elapsed=goal=0;laps=[];btn.textContent='Start';tick()});later(()=>{if(start)tick()},70);return}
 if(id==='paint'||id==='scribble_pad'){
 html('<canvas width="800" height="900" style="touch-action:none"></canvas><input type="color" id="ink"><input type="range" id="width" min="1" max="50" value="6">')
 let c=document.querySelector('canvas'),ctx=c.getContext('2d');ctx.lineCap='round'
 function clear(){ctx.fillStyle='white';ctx.fillRect(0,0,800,900)}
 clear();c.onpointerdown=e=>{c.setPointerCapture(e.pointerId);ctx.beginPath();ctx.moveTo(e.offsetX*800/c.clientWidth,e.offsetY*900/c.clientHeight)}
 c.onpointermove=e=>{if(!c.hasPointerCapture(e.pointerId))return;ctx.strokeStyle=$('ink').value;ctx.lineWidth=$('width').value;ctx.lineTo(e.offsetX*800/c.clientWidth,e.offsetY*900/c.clientHeight);ctx.stroke()}
 button('Clear',clear);button('Save PNG',()=>c.toBlob(b=>writeFile('drawing.png','image/png',b)));return}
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

