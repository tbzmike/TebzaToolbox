const assert=require('node:assert/strict'),D=require('./assets/document.js')
function shape(w,h,quad,dark=false,shadow=true){
 const q=quad.map(([x,y])=>({x,y})),d=new Uint8ClampedArray(w*h*4)
 function inside(x,y){return q.every((p,i)=>{let v=q[(i+1)%4];return (v.x-p.x)*(y-p.y)-(v.y-p.y)*(x-p.x)>=0})}
 for(let y=0;y<h;y++)for(let x=0;x<w;x++){let i=(y*w+x)*4,a=x/(w-1),b=y/(h-1),inPage=inside(a,b),base=inPage?(dark?45:shadow?166+70*a:225):(dark?224:55)
  if(inPage&&b>.29&&b<.72&&a>.25&&a<.70&&(y%13<3))base=dark?210:28
  d[i]=d[i+1]=d[i+2]=base;d[i+3]=255
  if(inPage&&a>.42&&a<.53&&b>.44&&b<.57){d[i]=30;d[i+1]=109;d[i+2]=207}
 }
 return {width:w,height:h,data:d}
}
const pages=[
 [[.20,.12],[.79,.20],[.86,.85],[.13,.78]],
 [[.44,.07],[.88,.43],[.65,.91],[.09,.55]],
 [[.19,.19],[.85,.11],[.76,.89],[.26,.78]],
 [[.13,.16],[.88,.16],[.88,.83],[.13,.83]]
]
for(const q of pages){let p=shape(256,210,q),r=D.detect(p);assert(r,JSON.stringify(q));let err=q.map(([x,y],i)=>Math.hypot(x-r.corners[i].x,y-r.corners[i].y));console.log('edge',r.confidence,err.map(x=>x.toFixed(3)));assert(Math.max(...err)<.07);let corrected=D.rectify(p,r.corners);assert(corrected.width>100&&corrected.height>100);let enhanced=D.enhance(corrected,'color');let blueCount=0,whiteCount=0,darkCount=0;for(let i=0;i<enhanced.data.length;i+=4){let [r,g,b]=enhanced.data.subarray(i,i+3);if(b-r>65&&b>g)blueCount++;if(r>210&&g>210&&b>210)whiteCount++;if(r<55&&g<55&&b<55)darkCount++}
 assert(blueCount>100,'colour graphics retained');assert(whiteCount>corrected.width*corrected.height*.30,'paper brightened');assert(darkCount>200,'dark text preserved');assert.equal(D.enhance(corrected,'original'),corrected)
 for(let mode of ['gray','bw']){let x=D.enhance(corrected,mode);for(let i=0;i<x.data.length;i+=4){assert.equal(x.data[i],x.data[i+1]);assert.equal(x.data[i],x.data[i+2]);if(mode==='bw')assert([0,255].includes(x.data[i]))}}
}
assert(D.detect(shape(256,210,pages[0],true,false)),'dark page against light background')
let blank={width:200,height:180,data:new Uint8ClampedArray(200*180*4).fill(137)};assert.equal(D.detect(blank),null)
let partial=shape(200,180,[[0,0],[.9,0],[.9,.9],[0,.9]]);assert.equal(D.detect(partial),null)
assert(!D.valid([{x:0,y:0},{x:1,y:1},{x:1,y:0},{x:0,y:1}]),'invalid crossing')
let full=D.rectify(blank,D.full());assert(Math.abs(full.width-200)<=2&&Math.abs(full.height-180)<=2)
console.log('PASS skew/rotation/dark page, RGB graphic preservation, text and paper enhancement, gray/bw/original, incomplete and uniform fallback, invalid corners.')
