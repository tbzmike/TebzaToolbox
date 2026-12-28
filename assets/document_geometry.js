// Offline document geometry. All points are normalized, clockwise from upper-left.
// The live pass examines only a tiny image; the full-resolution pass runs on Capture.
const DocumentScan=(()=>{
 const clamp=(v,a=0,b=1)=>Math.max(a,Math.min(b,v)),dist=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y),cross=(a,b,c)=>(b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x),area=p=>Math.abs(p.reduce((s,a,i)=>s+a.x*p[(i+1)%p.length].y-a.y*p[(i+1)%p.length].x,0))/2,full=()=>[{x:0,y:0},{x:1,y:0},{x:1,y:1},{x:0,y:1}]
 function hull(pts){
  pts.sort((a,b)=>a.x-b.x||a.y-b.y);let a=[],b=[]
  for(let p of pts){while(a.length>1&&cross(a[a.length-2],a[a.length-1],p)<=0)a.pop();a.push(p)}
  for(let i=pts.length-1;i>=0;i--){let p=pts[i];while(b.length>1&&cross(b[b.length-2],b[b.length-1],p)<=0)b.pop();b.push(p)}
  return a.slice(0,-1).concat(b.slice(0,-1))
 }
 function order(q){let k=0;for(let i=1;i<q.length;i++)if(q[i].x+q[i].y<q[k].x+q[k].y)k=i;return q.slice(k).concat(q.slice(0,k))}
 function valid(q){return q?.length===4&&q.every((p,i)=>Number.isFinite(p.x)&&Number.isFinite(p.y)&&p.x>=0&&p.x<=1&&p.y>=0&&p.y<=1&&cross(q[i],q[(i+1)%4],q[(i+2)%4])>.001&&dist(p,q[(i+1)%4])>.045)&&area(q)>.035}
 // Build an orientation-constrained Hough map. Long faint page edges receive
 // votes even when strong printed strokes dominate a global histogram.
 function gradientPage(image,g){
  const {width:w,height:h,data:d}=image,n=w*h,diag=Math.ceil(Math.hypot(w,h)),rhoSize=2*diag+3,origin=diag+1,angles=90,step=Math.PI/angles
  const gx=new Float32Array(n),gy=new Float32Array(n),magnitude=new Float32Array(n),acc=new Float32Array(angles*rhoSize),cos=new Float32Array(angles),sin=new Float32Array(angles)
  for(let a=0;a<angles;a++){cos[a]=Math.cos(a*step);sin[a]=Math.sin(a*step)}
  // The strongest of luminance or the two opponent-colour derivatives is used.
  // This catches equally bright coloured surfaces without treating colour as grey.
  function opponent(i,ch){let k=i*4;return ch===0?g[i]:ch===1?(d[k]-d[k+2])*.55:(d[k+1]-(d[k]+d[k+2])*.5)*.62}
  for(let y=2;y<h-2;y++)for(let x=2;x<w-2;x++){
   let i=y*w+x,best=0,xx=0,yy=0
   for(let ch=0;ch<3;ch++){
    let dx=(opponent(i+1-w,ch)+2*opponent(i+1,ch)+opponent(i+1+w,ch)-opponent(i-1-w,ch)-2*opponent(i-1,ch)-opponent(i-1+w,ch))*.25
    let dy=(opponent(i+w-1,ch)+2*opponent(i+w,ch)+opponent(i+w+1,ch)-opponent(i-w-1,ch)-2*opponent(i-w,ch)-opponent(i-w+1,ch))*.25
    let v=dx*dx+dy*dy;if(v>best){best=v;xx=dx;yy=dy}
   }gx[i]=xx;gy[i]=yy;magnitude[i]=Math.sqrt(best)
  }
  // Nonmaximum suppression limits thick blurred borders and wood-grain textures.
  for(let y=3;y<h-3;y++)for(let x=3;x<w-3;x++){
   let i=y*w+x,m=magnitude[i];if(m<3.7)continue
   let dx=gx[i],dy=gy[i],ax=Math.abs(dx),ay=Math.abs(dy),sx=dx>0?1:-1,sy=dy>0?1:-1
   let k=ax>ay*2?sx:ay>ax*2?sy*w:sx+sy*w
   if(m<magnitude[i+k]*.86||m<magnitude[i-k]*.86)continue
   let angle=Math.atan2(dy,dx);if(angle<0)angle+=Math.PI;if(angle>=Math.PI)angle-=Math.PI
   let a=Math.round(angle/step),weight=Math.min(4.5,Math.sqrt(m)*.70+.65)
   for(let j=-2;j<=2;j++){let a2=(a+j+angles)%angles,r=Math.round(x*cos[a2]+y*sin[a2])+origin;if(r>=0&&r<rhoSize)acc[a2*rhoSize+r]+=weight*(1-.12*Math.abs(j))}
  }
  // Select peaks with angular and positional separation, allowing both opposing sides.
  let peaks=[],minVotes=Math.min(w,h)*.15
  for(let a=0;a<angles;a++)for(let r=1;r<rhoSize-1;r++){
   let v=acc[a*rhoSize+r];if(v<minVotes||v<acc[a*rhoSize+r-1]||v<acc[a*rhoSize+r+1])continue
   if(a>0&&v<acc[(a-1)*rhoSize+r])continue;if(a<angles-1&&v<acc[(a+1)*rhoSize+r])continue
   peaks.push({a,r:r-origin,v,c:cos[a],s:sin[a]})
  }
  peaks.sort((a,b)=>b.v-a.v)
  let lines=[];for(let p of peaks){if(lines.some(q=>{let da=Math.abs(p.a-q.a);return Math.min(da,angles-da)<4&&Math.abs(p.r-(da>angles/2?-q.r:q.r))<6}))continue;lines.push(p);if(lines.length>=42)break}
  if(lines.length<4)return null
  const angular=(a,b)=>{let n=Math.abs(a-b);return Math.min(n,angles-n)}
  const cx=(w-1)*.5,cy=(h-1)*.5
  let pairs=[]
  for(let i=0;i<lines.length;i++)for(let j=i+1;j<lines.length;j++){
   let a=lines[i],b=lines[j],diff=angular(a.a,b.a);if(diff>17)continue
   let sa=a.r-cx*a.c-cy*a.s,sb=b.r-cx*b.c-cy*b.s;if(a.c*b.c+a.s*b.s<0)sb=-sb
   let gap=Math.abs(sa-sb);if(gap<Math.min(w,h)*.26||gap>diag*.99)continue
   pairs.push({a,b,score:Math.min(a.v,b.v)*.8+Math.max(a.v,b.v)*.2+gap*.20})
  }
  pairs.sort((a,b)=>b.score-a.score);pairs=pairs.slice(0,60)
  function intersect(a,b){let den=a.c*b.s-b.c*a.s;if(Math.abs(den)<.3)return null;return{x:(a.r*b.s-b.r*a.s)/den,y:(a.c*b.r-b.c*a.r)/den}}
  function side(a,b){
   let dx=b.x-a.x,dy=b.y-a.y,len=Math.hypot(dx,dy),nx=-dy/len,ny=dx/len,ok=0,consistent=0,polarity=0,sum=0,last=0,run=0,maxRun=0
   // Ignore the final few corner pixels: they are where two edge directions meet.
   for(let j=1;j<=20;j++){
    let x=a.x+dx*j/21,y=a.y+dy*j/21,best=0,signed=0
    for(let f=-3;f<=3;f++){let ix=Math.round(x+nx*f),iy=Math.round(y+ny*f);if(ix<2||ix>=w-2||iy<2||iy>=h-2)continue
      let p=iy*w+ix,m=magnitude[p],dot=gx[p]*nx+gy[p]*ny,perp=Math.abs(dot);if(m>=3.7&&perp/m>.79&&perp>best){best=perp;signed=dot}
    }
    if(best>4.0){ok++;sum+=Math.min(16,best);polarity+=Math.sign(signed);last=Math.sign(signed);run++;maxRun=Math.max(maxRun,run)}else{run=0;last=0}
   }
   return {support:ok/20,polarity:Math.abs(polarity)/Math.max(1,ok),strength:sum/20,run:maxRun/20}
  }
  let found=null,best=0,runner=null
  // Candidate intersections are tested only after geometry and border checks. A real
  // boundary needs evidence along ALL sides; we do not guess when a page is cropped.
  for(let i=0;i<pairs.length;i++)for(let j=i+1;j<pairs.length;j++){
   let u=pairs[i],v=pairs[j],a=u.a,b=u.b,c=v.a,e=v.b;if(angular(a.a,c.a)<20||angular(a.a,e.a)<20||angular(b.a,c.a)<20||angular(b.a,e.a)<20)continue
   let p=[intersect(a,c),intersect(a,e),intersect(b,e),intersect(b,c)],mx=Math.max(3,w*.017),my=Math.max(3,h*.017);if(p.some(t=>!t||t.x<mx||t.y<my||t.x>w-1-mx||t.y>h-1-my))continue
   let center={x:p.reduce((z,t)=>z+t.x,0)*.25,y:p.reduce((z,t)=>z+t.y,0)*.25}
   p.sort((a,b)=>Math.atan2(a.y-center.y,a.x-center.x)-Math.atan2(b.y-center.y,b.x-center.x))
   let q=order(p.map(t=>({x:t.x/(w-1),y:t.y/(h-1)})));if(!valid(q))continue
   let ratio=area(p)/n;if(ratio<.20||ratio>.93||Math.min(...p.map((z,i)=>dist(z,p[(i+1)%4])))<Math.min(w,h)*.27)continue
   let ss=p.map((z,i)=>side(z,p[(i+1)%4])),lo=Math.min(...ss.map(s=>s.support)),mean=ss.reduce((s,v)=>s+v.support,0)*.25,pol=ss.reduce((s,v)=>s+v.polarity,0)*.25,leastPol=Math.min(...ss.map(s=>s.polarity)),strength=ss.reduce((s,v)=>s+v.strength,0)*.25
   if(lo<.50||mean<.72||pol<.53||leastPol<.22||strength<3.3)continue
   let quality=mean*.53+lo*.17+pol*.12+Math.min(1,ratio/.70)*.18
   if(quality>best){runner=found;best=quality;found={corners:q,confidence:quality,method:'edge-lines'}}else if(!runner||quality>runner.confidence)runner={corners:q,confidence:quality}
  }
  // Ambiguous, similarly supported rectangles are not safe to crop automatically.
  if(found&&runner&&runner.confidence>best-.018&&area(found.corners)>.20){let delta=found.corners.reduce((s,p,i)=>s+dist(p,runner.corners[i]),0)*.25;if(delta>.11)return null}
  return found
 }
 function detect(image){
  const {width:w,height:h,data:d}=image,n=w*h;if(w<20||h<20)return null
  const raw=new Uint8Array(n),g=new Uint8Array(n),hist=new Int32Array(256)
  for(let i=0;i<n;i++)raw[i]=(d[4*i]*54+d[4*i+1]*183+d[4*i+2]*19)>>8
  // A small blur makes printed text and camera noise less likely to sever the paper region.
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){let i=y*w+x;let v=(raw[i]*4+raw[y*w+Math.max(x-1,0)]+raw[y*w+Math.min(x+1,w-1)]+raw[Math.max(y-1,0)*w+x]+raw[Math.min(y+1,h-1)*w+x])>>3;g[i]=v;hist[v]++}
  let sum=0;for(let i=0;i<256;i++)sum+=i*hist[i]
  let a=0,s=0,best=-1,otsu=128
  for(let i=0;i<256;i++){a+=hist[i];s+=hist[i]*i;if(!a||a===n)continue;let v=a*(n-a)*(s/a-(sum-s)/(n-a))**2;if(v>best){best=v;otsu=i}}
  function quant(p){let c=0;for(let i=0;i<256;i++){c+=hist[i];if(c>=n*p)return i}return 255}
  const lo=quant(.08),hi=quant(.92);if(hi-lo<15)return gradientPage(image,g)
  const thresholds=[otsu,otsu-18,otsu+18,(lo+hi)/2,lo+(hi-lo)*.28,lo+(hi-lo)*.68].map(x=>Math.round(clamp(x,10,245))).filter((v,i,a)=>a.findIndex(x=>Math.abs(x-v)<8)===i)
  const visited=new Uint8Array(n),queue=new Int32Array(n);let found=null,score=0
  const sample=(x,y)=>g[Math.round(clamp(y,0,h-1))*w+Math.round(clamp(x,0,w-1))]
  for(let t of thresholds)for(let sign of [1,-1]){
   visited.fill(0);const matches=i=>sign*(g[i]-t)>0
   for(let i=0;i<n;i++){
    if(visited[i]||!matches(i)){visited[i]=1;continue}
    let tail=1,head=0,touch=0,minX=w,maxX=0,minY=h,maxY=0;queue[0]=i;visited[i]=1
    // Row extrema yield the same convex hull as all pixels, without sorting tens of thousands.
    while(head<tail){let j=queue[head++],x=j%w,y=(j/w)|0
     if(x===0||y===0||x===w-1||y===h-1)touch++
     minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y)
     if(x&& !visited[j-1]){visited[j-1]=1;if(matches(j-1))queue[tail++]=j-1}
     if(x<w-1&&!visited[j+1]){visited[j+1]=1;if(matches(j+1))queue[tail++]=j+1}
     if(y&&!visited[j-w]){visited[j-w]=1;if(matches(j-w))queue[tail++]=j-w}
     if(y<h-1&&!visited[j+w]){visited[j+w]=1;if(matches(j+w))queue[tail++]=j+w}
    }
    if(tail<n*.11||tail>n*.86||touch>Math.min(w,h)*.19||maxX-minX<w*.23||maxY-minY<h*.23)continue
    let left=new Int16Array(h).fill(w),right=new Int16Array(h).fill(-1);for(let k=0;k<tail;k++){let j=queue[k],x=j%w,y=(j/w)|0;if(x<left[y])left[y]=x;if(x>right[y])right[y]=x}
    let p=[];for(let y=minY;y<=maxY;y++)if(right[y]>=0){p.push({x:left[y],y});if(right[y]!==left[y])p.push({x:right[y],y})}
    let poly=hull(p);if(poly.length<4)continue
    const hullArea=area(poly);if(hullArea<n*.14||hullArea>n*.94||tail/hullArea<.58)continue
    // Reduce the convex rim to a quadrilateral, retaining the largest corner turns.
    while(poly.length>4){let k=0,m=Infinity;for(let j=0;j<poly.length;j++){let a=poly[(j+poly.length-1)%poly.length],b=poly[j],c=poly[(j+1)%poly.length],v=Math.abs(cross(a,b,c));if(v<m){m=v;k=j}}poly.splice(k,1)}
    let qa=area(poly);if(qa/hullArea<.81)continue
    let q=order(poly.map(p=>({x:p.x/(w-1),y:p.y/(h-1)})));if(!valid(q))continue
    // Check perimeter contrast on both sides of all four edges; reject internal lines,
    // busy non-documents and partial pages instead of silently cropping them.
    let total=0,min=1
    for(let k=0;k<4;k++){let u=poly[k],v=poly[(k+1)%4],dx=v.x-u.x,dy=v.y-u.y,len=Math.hypot(dx,dy),nx=-dy/len,ny=dx/len,ok=0
     for(let m=1;m<=12;m++){let f=m/13,x=u.x+dx*f,y=u.y+dy*f,contrast=sign*(sample(x+nx*3,y+ny*3)-sample(x-nx*3,y-ny*3));if(contrast>9)ok+=1}
     min=Math.min(min,ok/12);total+=ok/12
    }
    let support=total/4;if(support<.50||min<.22)continue
    let quality=support*.57+Math.min(1,qa/n/.70)*.24+qa/hullArea*.12+Math.min(1,tail/hullArea)*.07
    if(quality>score){score=quality;found={corners:q,confidence:quality,method:'contour'}}
   }
  }
  // High-contrast intact contours are inexpensive and reliable. When lighting
  // splits a page into multiple regions or its surface matches the desk, compare
  // long coherent line evidence instead of discarding it outright.
  if(found&&score>=.85)return found
  const lines=gradientPage(image,g)
  if(lines&&(!found||lines.confidence>=score-.035&&area(lines.corners)>area(found.corners)*1.035||lines.confidence>score+.06))return lines
  return found&&score>=.69?found:null
 }
 function rectify(src,q,maxSide=4000){
  if(!valid(q))throw Error('Keep the four corners in order around the page.')
  let sw=src.width,sh=src.height,p=q.map(p=>({x:p.x*(sw-1),y:p.y*(sh-1)}))
  let wd=Math.max(dist(p[0],p[1]),dist(p[3],p[2])),ht=Math.max(dist(p[0],p[3]),dist(p[1],p[2])),scale=Math.min(1,maxSide/Math.max(wd,ht)),w=Math.max(2,Math.round((wd+1)*scale)),h=Math.max(2,Math.round((ht+1)*scale))
  let [a,b,c,d]=p,dx1=b.x-c.x,dx2=d.x-c.x,dx3=a.x-b.x+c.x-d.x,dy1=b.y-c.y,dy2=d.y-c.y,dy3=a.y-b.y+c.y-d.y,den=dx1*dy2-dx2*dy1
  let g=0,k=0;if(Math.abs(den)>1e-8){g=(dx3*dy2-dx2*dy3)/den;k=(dx1*dy3-dx3*dy1)/den}
  let A=b.x-a.x+g*b.x,B=d.x-a.x+k*d.x,D=b.y-a.y+g*b.y,E=d.y-a.y+k*d.y
  let out=new Uint8ClampedArray(w*h*4),pixels=src.data
  for(let y=0,i=0;y<h;y++){let v=y/(h-1);for(let x=0;x<w;x++,i+=4){let u=x/(w-1),z=g*u+k*v+1,sx=clamp((A*u+B*v+a.x)/z,0,sw-1),sy=clamp((D*u+E*v+a.y)/z,0,sh-1),ix=Math.floor(sx),iy=Math.floor(sy),fx=sx-ix,fy=sy-iy,ix2=Math.min(ix+1,sw-1),iy2=Math.min(iy+1,sh-1),j=(iy*sw+ix)*4,j2=(iy*sw+ix2)*4,j3=(iy2*sw+ix)*4,j4=(iy2*sw+ix2)*4
   for(let ch=0;ch<3;ch++)out[i+ch]=(pixels[j+ch]*(1-fx)+pixels[j2+ch]*fx)*(1-fy)+(pixels[j3+ch]*(1-fx)+pixels[j4+ch]*fx)*fy
   out[i+3]=255
  }}
  return {width:w,height:h,data:out}
 }
 function enhance(src,mode='color'){
  const {width:w,height:h,data}=src;if(mode==='original')return src
  // Work on the full rectified image. A coarse neutral highlight reference removes
  // gradual shading; the brightest neutral pixels are preferred over photos/logos.
  const nx=Math.min(16,Math.max(7,Math.ceil(w/95))),ny=Math.min(16,Math.max(7,Math.ceil(h/95))),refs=new Float32Array(nx*ny),luma=new Uint8Array(w*h),stable=new Uint8Array(nx*ny)
  let global=new Uint32Array(256),count=0
  for(let p=0,i=0;p<luma.length;p++,i+=4){let r=data[i],g=data[i+1],b=data[i+2],v=(r*54+g*183+b*19)>>8;luma[p]=v;if((p&15)===0&&Math.max(r,g,b)-Math.min(r,g,b)<46){global[v]++;count++}}
  function high(hist,n,f){if(!n)return 0;let s=0;for(let i=255;i>=0;i--){s+=hist[i];if(s>=n*f)return i}return 0}
  const white=high(global,count,.14),darkSource=white<145
  // Keeping low-key/dark paper dark avoids visibly changing graphic-heavy originals.
  // For a bright document, permit local lift up to ~2x only where reliable paper
  // reference exists; do not blow out the coloured parts of a logo.
  for(let j=0;j<ny;j++)for(let k=0;k<nx;k++){
   let hist=new Uint32Array(256),n=0,all=0
   for(let y=Math.floor(j*h/ny);y<Math.floor((j+1)*h/ny);y+=3)for(let x=Math.floor(k*w/nx);x<Math.floor((k+1)*w/nx);x+=3){
    let p=y*w+x,i=p*4,r=data[i],g=data[i+1],b=data[i+2];all++
    if(Math.max(r,g,b)-Math.min(r,g,b)<=Math.max(30,luma[p]*.22)){hist[luma[p]]++;n++}
   }
   let t=high(hist,n,.17),p=j*nx+k
   if(n>all*.09&&t>Math.max(80,white*.42)){refs[p]=t;stable[p]=1}else refs[p]=Math.max(white,125)
  }
  // Fill uncertain graphic-only tiles from neighboring paper rather than inventing
  // a background. Light smoothing keeps tiles invisible in the output.
  for(let pass=0;pass<3;pass++){
   let old=refs.slice()
   for(let y=0;y<ny;y++)for(let x=0;x<nx;x++){let p=y*nx+x;if(stable[p])continue;let s=0,n=0
    for(let j=-1;j<=1;j++)for(let k=-1;k<=1;k++){let z=clamp(y+j,0,ny-1)*nx+clamp(x+k,0,nx-1);if(stable[z]){s+=old[z];n++}}
    if(n){refs[p]=s/n}
   }
  }
  const smooth=refs.slice()
  for(let y=0;y<ny;y++)for(let x=0;x<nx;x++){let p=y*nx+x,s=refs[p]*4,n=4
   for(let [dx,dy] of [[-1,0],[1,0],[0,-1],[0,1]]){s+=refs[clamp(y+dy,0,ny-1)*nx+clamp(x+dx,0,nx-1)];n++}smooth[p]=s/n
  }
  let result=new Uint8ClampedArray(data.length)
  for(let y=0;y<h;y++){let gy=clamp((y+.5)/h*ny-.5,0,ny-1),iy=gy|0,fy=gy-iy,j=Math.min(iy+1,ny-1)
   for(let x=0;x<w;x++){let gx=clamp((x+.5)/w*nx-.5,0,nx-1),ix=gx|0,fx=gx-ix,k=Math.min(ix+1,nx-1),p=y*w+x,i=p*4,bg=(smooth[iy*nx+ix]*(1-fx)+smooth[iy*nx+k]*fx)*(1-fy)+(smooth[j*nx+ix]*(1-fx)+smooth[j*nx+k]*fx)*fy
    let l=luma[p],near=(luma[y*w+Math.max(0,x-1)]+luma[y*w+Math.min(w-1,x+1)]+luma[Math.max(y-1,0)*w+x]+luma[Math.min(h-1,y+1)*w+x])/4
    let r=data[i],g=data[i+1],b=data[i+2],sat=Math.max(r,g,b)-Math.min(r,g,b),gain=darkSource?1:clamp(244/Math.max(100,bg),1,2.05)
    // Mild unsharp mask with a noise threshold, avoiding halos on strong edges.
    let edge=l-near,detail=Math.abs(edge)>2.8?clamp(edge*.48,-20,20):0
    let normalized=l*gain,contrast=darkSource?1.07:normalized<126?1.26:1.14,target=clamp((normalized-126)*contrast+126+detail,0,255)
    if(mode==='bw'){target=target<166?0:255;result[i]=result[i+1]=result[i+2]=target}
    else if(mode==='gray')result[i]=result[i+1]=result[i+2]=target
    else{
     // Keep hue/saturation of vivid graphics: primarily adjust neutral text/paper.
     // Cap brightening so a saturated ink channel cannot clip into white.
     let chromaWeight=1-Math.min(.90,sat/145),delta=(target-l)*chromaWeight
     if(sat>28&&delta>0)delta=Math.min(delta,(255-Math.max(r,g,b))*.90)
     result[i]=clamp(r+delta,0,255);result[i+1]=clamp(g+delta,0,255);result[i+2]=clamp(b+delta,0,255)
    }result[i+3]=255
   }
  }
  return {width:w,height:h,data:result}
 }
 return {detect,rectify,enhance,valid,full,area}
})()
if(typeof module!=='undefined')module.exports=DocumentScan

