"""Read Android HPROF shallow histogram without loading heap objects into Python RAM."""
import argparse,mmap,struct,collections,json
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('heap');p.add_argument('--output',required=True);a=p.parse_args()
names={};classes={};hist=collections.defaultdict(lambda:[0,0]);sizes=collections.Counter();largest=[];class_meta={}
with open(a.heap,'rb') as f, mmap.mmap(f.fileno(),0,access=mmap.ACCESS_READ) as m:
 end=m.find(b'\0'); header=m[:end].decode('ascii');ids=struct.unpack_from('>I',m,end+1)[0];pos=end+13
 def u1(at):return m[at]
 def u2(at):return struct.unpack_from('>H',m,at)[0]
 def u4(at):return struct.unpack_from('>I',m,at)[0]
 def ident(at):return int.from_bytes(m[at:at+ids],'big')
 width={2:ids,4:1,5:2,6:4,7:8,8:1,9:2,10:4,11:8}
 types={4:'boolean',5:'char',6:'float',7:'double',8:'byte',9:'short',10:'int',11:'long'}
 def record(key,size,obj):
  h=hist[key];h[0]+=1;h[1]+=size
  if size>=1048576:largest.append((size,obj,key))
 while pos<len(m):
  tag=u1(pos);length=u4(pos+5);start=pos+9;stop=start+length;pos=stop
  if tag==1:names[ident(start)]=m[start+ids:stop].decode('utf8','replace')
  elif tag==2:classes[ident(start+4)]=ident(start+8+ids)
  elif tag in (0x0c,0x1c):
   q=start
   while q<stop:
    st=u1(q);q+=1
    if st in (0xff,0x05,0x07,0x89,0x8a,0x8b,0x8c,0x8d,0x90):q+=ids
    elif st in (0x01,):q+=2*ids
    elif st in (0x02,0x03,0x08,0x8e):q+=ids+8
    elif st in (0x04,0x06):q+=ids+4
    elif st==0xfe:q+=4+ids
    elif st==0x20:
     obj=ident(q);q+=ids+4;super_id=ident(q);q+=ids*6;instance_size=u4(q);q+=4
     constants=u2(q);q+=2
     for _ in range(constants):q+=2;t=u1(q);q+=1+width[t]
     static=u2(q);q+=2
     for _ in range(static):q+=ids;t=u1(q);q+=1+width[t]
     fields=u2(q);q+=2;field_data=[]
     for _ in range(fields):name=ident(q);t=u1(q+ids);q+=ids+1;field_data.append((name,t))
     class_meta[obj]=(super_id,instance_size,field_data)
    elif st==0x21:
     obj=ident(q);cls=ident(q+ids+4);n=u4(q+ids*2+4);q+=ids*2+8+n;record(('class',cls),n+ids*2,obj)
    elif st==0x22:
     obj=ident(q);n=u4(q+ids+4);cls=ident(q+ids+8);q+=ids*2+8+n*ids;record(('class',cls),n*ids+ids*2,obj)
    elif st in (0x23,0xc3):
     obj=ident(q);n=u4(q+ids+4);t=u1(q+ids+8);q+=ids+9+(n*width[t] if st==0x23 else 0);size=n*width[t]+ids*2;record(('primitive',t),size,obj);sizes[(t,n)]+=1
    else:raise RuntimeError(f'Unknown heap tag {st:#x} at {q-1:#x}, segment {start:#x}')
   if q!=stop:raise RuntimeError('heap segment length mismatch')
 def label(key):return types.get(key[1],str(key[1]))+'[]' if key[0]=='primitive' else names.get(classes.get(key[1]),hex(key[1])).replace('/','.')
 rows=[{'class':label(k),'count':v[0],'shallow_bytes_estimate':v[1]} for k,v in hist.items()];rows.sort(key=lambda x:x['shallow_bytes_estimate'],reverse=True)
 report={'header':header,'id_size':ids,'note':'Shallow size estimates; excludes native/GPU and not a dominator/retained-size result. Array header estimated as2 IDs.','histogram':rows,'large_objects':[{'bytes':s,'id':hex(i),'class':label(k)} for s,i,k in sorted(largest,reverse=True)[:100]],'common_primitive_array_sizes':[{'type':types[t],'length':n,'count':c,'payload_bytes':width[t]*n*c} for (t,n),c in sizes.most_common(40)]}
 Path(a.output).write_text(json.dumps(report,indent=2),encoding='utf8')
 for row in rows[:25]:print(f"{row['shallow_bytes_estimate']/1048576:9.1f} MiB {row['count']:10d} {row['class']}")
