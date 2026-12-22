const equal=(a,b)=>a===null&&b===null||a!==null&&b!==null&&a.slot===b.slot&&a.name===b.name&&a.lat===b.lat&&a.lon===b.lon;
export function planFavoritesMerge({local,cloud,baseline=null}){
 const map=x=>new Map((x??[]).map(item=>[item.slot,item]));
 const l=map(local),r=map(cloud),b=map(baseline),merged=[],conflicts=[];
 for(let slot=0;slot<5;slot++){
  const mine=l.get(slot)??null,theirs=r.get(slot)??null,base=b.get(slot)??null;
  let pick=null;
  if(equal(mine,theirs))pick=mine;
  else if(baseline===null&&!mine)pick=theirs;
  else if(baseline===null&&!theirs)pick=mine;
  else if(baseline!==null&&equal(mine,base))pick=theirs;
  else if(baseline!==null&&equal(theirs,base))pick=mine;
  else{conflicts.push({slot,local:mine,cloud:theirs});continue;}
  if(pick)merged.push(pick);
 }
 return {merged,conflicts};
}
export function resolveFavoritesMerge(plan,choices){
 const picked=plan.merged.slice();
 for(const x of plan.conflicts){
  const v=choices?.[x.slot];if(v!=='local'&&v!=='cloud')return null;
  if(x[v])picked.push(x[v]);
 }
 return picked.sort((a,b)=>a.slot-b.slot);
}
