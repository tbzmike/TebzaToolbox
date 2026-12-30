// Dedicated persistent local notes, checklists and counters. Existing data
// migrates once; the old single-entry keys remain as a safety backup.
function dailyTool(id){
 if(!['notes','checklist','counter'].includes(id))return false;
 const notes=id==='notes',check=id==='checklist',key='daily.'+id+'.v1',max=notes?60:check?40:60;
 const uid=()=>Array.from(crypto.getRandomValues(new Uint32Array(3)),x=>x.toString(36)).join('-'),date=ms=>new Date(ms).toLocaleString();
 function item(title){return {id:uid(),title,updated:Date.now(),...(notes?{text:''}:check?{tasks:[]}:{value:0,step:1,changes:[]})}}
 let state;
 try{let v=JSON.parse(localStorage.getItem(key)||'null');if(v?.version===1&&Array.isArray(v.items)&&v.items.length)state=v}catch{}
 if(!state){let a=item(notes?'My notes':check?'My checklist':'Counter 1');try{if(notes)a.text=localStorage.notes||'';if(check){let l=JSON.parse(localStorage.list||'[]');if(Array.isArray(l))a.tasks=l.filter(x=>Array.isArray(x)&&typeof x[0]==='string').map(x=>({id:uid(),text:x[0],done:!!x[1]}))}}catch{}state={version:1,items:[a],selected:a.id}}
 let active=()=>state.items.find(x=>x.id===state.selected)||state.items[0],undo;
 state.selected=active().id;
 html('<div class="dailyCard"><label>Workspace<select id="dailyList"></select></label><div class="row"><button id="dailyNew">+ New</button><button id="dailyDelete">Delete</button><button id="dailyExport">Export</button></div><p id="dailySaveState" role="status"></p><label>Title<input id="dailyTitle" maxlength="80" placeholder="Give it a name"></label></div><div id="dailyWork" class="dailyCard"></div>')
 const list=$('dailyList'),work=$('dailyWork'),title=$('dailyTitle'),saveStatus=$('dailySaveState');
 function save(updated=true){if(updated)active().updated=Date.now();try{localStorage.setItem(key,JSON.stringify(state));saveStatus.textContent='On this device · '+date(active().updated)}catch{saveStatus.textContent='Could not save. Export a copy before leaving.'}}
 function fillList(){list.replaceChildren();for(let a of state.items){let o=document.createElement('option');o.value=a.id;o.textContent=a.title||'Untitled';list.append(o)}list.value=active().id;title.value=active().title||'';$('dailyNew').disabled=state.items.length>=max;$('dailyDelete').disabled=state.items.length<=1}
 title.oninput=()=>{active().title=title.value.slice(0,80);let o=[...list.options].find(x=>x.value===active().id);if(o)o.textContent=active().title||'Untitled';save()};
 $('dailyNew').onclick=()=>{if(state.items.length>=max)return;let a=item((notes?'Note':check?'Checklist':'Counter')+' '+(state.items.length+1));state.items.push(a);state.selected=a.id;undo=null;fillList();render();save();title.select()};
 $('dailyDelete').onclick=()=>{if(state.items.length<=1||!confirm('Delete this workspace?'))return;state.items=state.items.filter(x=>x.id!==active().id);state.selected=state.items[0].id;undo=null;fillList();render();save()};
 list.onchange=()=>{state.selected=list.value;undo=null;fillList();render();save(false)};
 $('dailyExport').onclick=()=>{let a=active(),text=a.title+'\n\n';if(notes)text+=a.text;else if(check)text+=a.tasks.map(t=>(t.done?'[x] ':'[ ] ')+t.text).join('\n');else text+='Count: '+a.value+'\nStep: '+a.step+'\n'+a.changes.map(c=>date(c.time)+' | '+c.value).join('\n');writeFile(id+'.txt','text/plain',new Blob([text],{type:'text/plain'}))};
 function render(){const a=active();
  if(notes){
   work.innerHTML='<textarea id="entry" maxlength="150000" placeholder="Write your note…"></textarea><div class="dailyMetrics"><span id="dailyWords"></span><span id="dailyChars"></span></div><div class="row"><button id="dailyCopy">Copy note</button><button id="dailyInsert">Insert date</button></div>';
   let e=$('entry');e.value=a.text;
   function metrics(){let words=e.value.trim()?e.value.trim().split(/\s+/u).length:0;$('dailyWords').textContent=words+' words';$('dailyChars').textContent=e.value.length+' characters';notice(a.title||'Untitled',words+' words · saved locally when edited')}
   e.oninput=()=>{a.text=e.value;save();metrics()};$('dailyCopy').onclick=()=>N.copy(a.text);$('dailyInsert').onclick=()=>{let text=date(Date.now());if(e.value.length+text.length>150000)return notice('Note limit reached','Export a copy.');e.setRangeText(text,e.selectionStart,e.selectionEnd,'end');e.oninput();e.focus()};metrics();return;
  }
  if(check){
   work.innerHTML='<div class="row"><input id="entry" maxlength="500" placeholder="New item"><button id="dailyAdd">Add item</button></div><div class="dailyProgress"><span id="dailyProgressFill"></span></div><div class="row"><button id="dailyFilter">Show: all</button><button id="dailyClearDone">Clear done</button><button id="dailyUndo">Undo</button></div><div id="dailyTasks"></div>';
   let view='all';
   function draw(){let done=a.tasks.filter(t=>t.done).length,total=a.tasks.length;$('dailyProgressFill').style.width=(total?100*done/total:0)+'%';$('dailyClearDone').disabled=!done;$('dailyUndo').disabled=!undo;notice((total-done)+' remaining',done+' completed / '+total+' items');$('dailyTasks').replaceChildren();
    for(let [i,t] of a.tasks.entries()){if(view==='open'&&t.done||view==='done'&&!t.done)continue;let row=document.createElement('div');row.className='dailyTask';let toggle=document.createElement('button');toggle.className='task';toggle.setAttribute('aria-pressed',String(t.done));toggle.textContent=(t.done?'☑ ':'☐ ')+t.text;toggle.onclick=()=>{t.done=!t.done;undo=null;save();draw()};row.append(toggle);
     let edit=document.createElement('button');edit.textContent='✎';edit.setAttribute('aria-label','Edit item '+(i+1));edit.onclick=()=>{let input=document.createElement('input');input.type='text';input.maxLength=500;input.value=t.text;input.setAttribute('aria-label','Edit item name');let apply=document.createElement('button');apply.textContent='Save';apply.onclick=()=>{if(input.value.trim()){t.text=input.value.trim();undo=null;save();draw()}};row.replaceChildren(input,apply);input.focus()};row.append(edit);
     let del=document.createElement('button');del.textContent='×';del.setAttribute('aria-label','Remove item '+(i+1));del.onclick=()=>{undo=a.tasks.slice();a.tasks.splice(i,1);save();draw()};row.append(del);$('dailyTasks').append(row)}
    if(!$('dailyTasks').children.length){let p=document.createElement('p');p.textContent=view==='all'?'Nothing to check off yet.':'No items match this view.';$('dailyTasks').append(p)}
   }
   function add(){let e=$('entry'),text=e.value.trim();if(!text)return;if(a.tasks.length>=500)return notice('List is full','Export or clear completed items.');a.tasks.push({id:uid(),text,done:false});e.value='';undo=null;save();draw()}
   $('dailyAdd').onclick=add;$('entry').onkeydown=e=>{if(e.key==='Enter'){e.preventDefault();add()}};$('dailyFilter').onclick=()=>{view=({all:'open',open:'done',done:'all'})[view];$('dailyFilter').textContent='Show: '+view;draw()};
   $('dailyClearDone').onclick=()=>{undo=a.tasks.slice();a.tasks=a.tasks.filter(x=>!x.done);save();draw()};$('dailyUndo').onclick=()=>{if(undo){a.tasks=undo;undo=null;save();draw()}};draw();return;
  }
  work.innerHTML='<div class="dailyCounter"><strong id="dailyCount">0</strong><div class="row"><button id="dailyMinus">− 1</button><button id="dailyPlus">+ 1</button></div></div><label>Step size<input id="dailyStep" type="number" step="1" min="1" max="1000000" value="1"></label><div class="row"><button id="dailyUndo">Undo</button><button id="dailyReset">Reset</button></div><div id="dailyHistory"></div>';
  $('dailyStep').value=a.step;
  function draw(){ $('dailyCount').textContent=a.value;$('dailyPlus').textContent='+ '+a.step;$('dailyMinus').textContent='− '+a.step;$('dailyUndo').disabled=!a.changes.length;let h=$('dailyHistory');h.replaceChildren();for(let c of a.changes.slice(0,8)){let p=document.createElement('p');p.textContent=date(c.time)+' · '+c.previous+' → '+c.value;h.append(p)}notice(String(a.value),'Step '+a.step+' · local counter') }
  function change(value){if(!Number.isSafeInteger(value))return notice('Count limit reached');a.changes.unshift({time:Date.now(),previous:a.value,value});a.changes=a.changes.slice(0,100);a.value=value;save();draw()}
  $('dailyPlus').onclick=()=>change(a.value+a.step);$('dailyMinus').onclick=()=>change(a.value-a.step);
  $('dailyStep').onchange=()=>{let n=$('dailyStep').valueAsNumber;if(!Number.isInteger(n)||n<1||n>1000000){$('dailyStep').value=a.step;return notice('Use a whole positive step up to 1,000,000')}a.step=n;save();draw()};
  $('dailyUndo').onclick=()=>{let c=a.changes.shift();if(c){a.value=c.previous;save();draw()}};$('dailyReset').onclick=()=>{if(a.value&&confirm('Reset this counter to zero?'))change(0)};draw()
 }
 fillList();render();save(false);return true
}
