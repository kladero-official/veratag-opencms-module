// Builds the installable OpenCms module ZIP from this repository. Needs Node.js and Docker.
import {spawnSync} from 'node:child_process';
import {readFileSync,rmSync} from 'node:fs';
import {files,writeZip} from './package-module.mjs';
const {name,version}=JSON.parse(readFileSync('package.json','utf8'));
if(!/^[a-z0-9-]+$/.test(name)||!/^\d+\.\d+\.\d+$/.test(version))throw new Error('Invalid package name or version.');
const images=JSON.parse(readFileSync('scripts/image-lock.json','utf8'));
const compiled='.build/release';
rmSync(compiled,{recursive:true,force:true});
const args=['build','--file','scripts/Dockerfile','--output',`type=local,dest=${compiled}`,'--build-arg',`VERSION=${version}`];
for(const [argument,key] of [['NODE_IMAGE','node'],['OPENCMS_IMAGE','opencms'],['MAVEN_IMAGE','maven']]){
 if(typeof images[key]!=='string'||!/@sha256:[a-f0-9]{64}$/.test(images[key]))throw new Error(`Missing pinned image: ${key}`);
 args.push('--build-arg',`${argument}=${images[key]}`);
}
const result=spawnSync('docker',[...args,'.'],{stdio:'inherit'});
if(result.error)throw new Error(`Docker is required to build the module: ${result.error.message}`);
if(result.status!==0)throw new Error(`docker build exited ${result.status??result.signal}`);
const base='system/modules/com.kladero.veratag.opencms';
const entries=new Map(files('src/module/resources'));
for(const [file,bytes] of files(`${compiled}/admin`)){
 const path=`${base}/resources/admin/${file}`;
 if(!entries.has(path))throw new Error(`Admin file missing from the module resources: ${path}`);
 entries.set(path,bytes);
}
entries.set(`${base}/lib/veratag-module.jar`,readFileSync(`${compiled}/veratag-module.jar`));
entries.set('manifest.xml',readFileSync('src/module/manifest.xml'));
const output=`dist/${name}-${version}.zip`;
writeZip(output,[...entries]);
console.log(`Module written to ${output}`);
