import {readFileSync,readdirSync,lstatSync,writeFileSync,mkdirSync} from 'node:fs';
import {dirname,join} from 'node:path';
import {deflateRawSync} from 'node:zlib';

const crcTable=Uint32Array.from({length:256},(_,value)=>{let c=value;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0);return c>>>0;});
export function crc32(bytes){let crc=0xffffffff;for(const byte of bytes)crc=(crc>>>8)^crcTable[(crc^byte)&255];return (crc^0xffffffff)>>>0;}
export function safeName(name){if(!name||name.includes('\\')||name.includes('\0')||name.startsWith('/')||name.split('/').some(part=>part==='..'||part==='.'||!part)||/^[A-Za-z]:/.test(name))throw new Error(`Unsafe ZIP path: ${name}`);return name;}
export function files(directory,prefix=''){
 const entries=[];
 for(const name of readdirSync(directory).sort()){
  const path=join(directory,name),relative=prefix+name,stat=lstatSync(path);safeName(relative);
  if(stat.isSymbolicLink())throw new Error(`Symbolic link forbidden: ${path}`);
  if(stat.isDirectory())entries.push(...files(path,relative+'/'));
  else if(stat.isFile())entries.push([relative,readFileSync(path)]);
  else throw new Error(`Non-regular input: ${path}`);
 }
 return entries;
}
const text=/\.(?:xml|java|jsp|json|js|mjs|ts|tsx|css|html|properties|sql|md|txt|svg|yaml|yml)$/i;
export function writeZip(output,entries){
 const sorted=[...entries].sort(([a],[b])=>a<b?-1:a>b?1:0),local=[],central=[],seen=new Set();let offset=0;
 if(sorted.length>65535)throw new Error('ZIP64 is not supported.');
 for(const [name,raw] of sorted){
  safeName(name);if(seen.has(name))throw new Error(`Duplicate ZIP entry: ${name}`);seen.add(name);
  const bytes=text.test(name)?Buffer.from(raw.toString('utf8').replace(/\r\n/g,'\n')):raw;
  const path=Buffer.from(name),compressed=deflateRawSync(bytes,{level:9}),crc=crc32(bytes);
  if(path.length>65535||Math.max(bytes.length,compressed.length,offset)>0xffffffff)throw new Error('ZIP64 is not supported.');
  const head=Buffer.alloc(30);head.writeUInt32LE(0x04034b50);head.writeUInt16LE(20,4);head.writeUInt16LE(0x800,6);head.writeUInt16LE(8,8);head.writeUInt16LE(0x5021,12);head.writeUInt32LE(crc,14);head.writeUInt32LE(compressed.length,18);head.writeUInt32LE(bytes.length,22);head.writeUInt16LE(path.length,26);
  const c=Buffer.alloc(46);c.writeUInt32LE(0x02014b50);c.writeUInt16LE(20,4);c.writeUInt16LE(20,6);c.writeUInt16LE(0x800,8);c.writeUInt16LE(8,10);c.writeUInt16LE(0x5021,14);c.writeUInt32LE(crc,16);c.writeUInt32LE(compressed.length,20);c.writeUInt32LE(bytes.length,24);c.writeUInt16LE(path.length,28);c.writeUInt32LE(offset,42);
  local.push(head,path,compressed);central.push(c,path);offset+=head.length+path.length+compressed.length;
 }
 const directory=Buffer.concat(central),end=Buffer.alloc(22);end.writeUInt32LE(0x06054b50);end.writeUInt16LE(sorted.length,8);end.writeUInt16LE(sorted.length,10);end.writeUInt32LE(directory.length,12);end.writeUInt32LE(offset,16);
 mkdirSync(dirname(output),{recursive:true});writeFileSync(output,Buffer.concat([...local,directory,end]));
}
export function entryChecksums(bytes){
 const end=bytes.length-22;if(end<0||bytes.readUInt32LE(end)!==0x06054b50||bytes.readUInt16LE(end+20)!==0)throw new Error('Expected canonical ZIP directory.');
 const count=bytes.readUInt16LE(end+10);let offset=bytes.readUInt32LE(end+16);const entries=new Map();
 for(let i=0;i<count;i++){
  if(bytes.readUInt32LE(offset)!==0x02014b50)throw new Error('Invalid ZIP central entry.');
  const length=bytes.readUInt16LE(offset+28),extra=bytes.readUInt16LE(offset+30),comment=bytes.readUInt16LE(offset+32),name=bytes.subarray(offset+46,offset+46+length).toString('utf8');safeName(name);
  if(entries.has(name))throw new Error(`Duplicate ZIP entry: ${name}`);entries.set(name,bytes.readUInt32LE(offset+16));offset+=46+length+extra+comment;
 }
 if(offset!==end)throw new Error('Unexpected ZIP directory size.');return entries;
}
