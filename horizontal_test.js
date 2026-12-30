const assert=require('assert'),G=require('./assets/horizontal.js')
const g=9.80665,rad=Math.PI/180
function sensor(deg,roll=0){return [g*Math.cos(deg*rad)*Math.cos(roll*rad),g*Math.cos(deg*rad)*Math.sin(roll*rad),g*Math.sin(deg*rad)]}
for(let deg of [-30,0,8,30,45,60,85,90])for(let roll of [0,30,90,180,270]){
 let a=G.angle(...sensor(deg,roll));assert(Math.abs(a-deg)<1e-5,'device roll must not bias rear ray depression')
}
assert(Math.abs(G.estimate(1.5,45)-1.5)<1e-9)
assert(Math.abs(G.estimate(1.5,30)-2.598076211)<1e-8)
assert(Math.abs(G.estimate(1.5,60)-.866025404)<1e-8)
for(let a of [-5,0,1,7.99,85.01,90,NaN])assert.strictEqual(G.estimate(1.5,a),null)
for(let height of [-1,0,.09,20.01,NaN])assert.strictEqual(G.estimate(height,45),null)
for(let values of [[0,0,0],[1,2,30],[NaN,0,0],[0,0,Infinity]])assert.strictEqual(G.angle(...values),null)
let stable=Array.from({length:6},(_,i)=>({angle:45+i*.1,time:i*90}))
assert(Math.abs(G.stable(stable)-45.25)<1e-7)
assert.strictEqual(G.stable(stable.slice(0,4)),null)
assert.strictEqual(G.stable(stable.map((s,i)=>({...s,time:i*20}))),null)
assert.strictEqual(G.stable(stable.map((s,i)=>({...s,angle:i===2?49:45}))),null)
console.log('PASS rear optical axis gravity math (roll independent), calibrated ground distance, horizon/height/motion limits, stable sensor window')
const off=G.calibration(1.5,1.5,42);require('assert')(Math.abs(off-3)<1e-9)
require('assert')(Math.abs(G.estimate(1.5,42+off)-1.5)<1e-9)
require('assert')(G.calibration(1.5,10,42)===null)
let bounds=G.sensitivity(1.5,45);require('assert')(bounds[0]<1.5&&bounds[1]>1.5)
console.log('PASS measured angle offset and sensitivity range')
