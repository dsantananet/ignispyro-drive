import {createHash} from 'node:crypto';
import {createReadStream} from 'node:fs';
import {execFileSync} from 'node:child_process';
import {fileURLToPath} from 'node:url';
import {parseArgs} from 'node:util';
const repo='https://github.com/dsantananet/ignispyro-drive',app='pt.ignispyro.drive';
const pinnedSign='32D97B0A08836F388FECBD42DC69A3DB22084115AEB6A218D9D1EDA92F11E9D1';
const digest=/^[A-F0-9]{64}$/;
export function buildManifest({packageName,versionName,versionCode,apkUrl,sha256,signerSha256,publishedAt}){
 if(packageName!==app||typeof versionName!=='string'||!/^\d{1,2}\.\d{1,2}\.\d{1,3}-beta\.\d{1,2}$/.test(versionName)||
    !Number.isSafeInteger(versionCode)||versionCode<1||versionCode>2100000000||apkUrl!==repo+'/releases/download/v'+versionName+'/IGNISPYRO-Drive-'+versionName+'.apk'||
    !digest.test(sha256)||signerSha256!==pinnedSign||
    typeof publishedAt!=='string'||!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/.test(publishedAt)||!Number.isFinite(Date.parse(publishedAt))||
    new Date(publishedAt).toISOString().replace('.000Z','Z')!==publishedAt)throw Error('Metadados Android inválidos ou assinante inesperado.');
 return {schema:1,packageName,channel:'github-beta',versionName,versionCode,apkUrl,sha256,signerSha256,publishedAt};
}
async function main(){
 const {values}=parseArgs({options:{apk:{type:'string'},url:{type:'string'},'expected-sha256':{type:'string'},'published-at':{type:'string'},apksigner:{type:'string',default:'apksigner'},aapt:{type:'string',default:'aapt'}}});
 if(!values.apk||!values.url||!values['expected-sha256']||!values['published-at'])throw Error('Indica APK público já verificado, URL, checksum esperado e data GitHub.');
 const h=createHash('sha256');for await(const chunk of createReadStream(values.apk))h.update(chunk);
 const sha256=h.digest('hex').toUpperCase();
 if(sha256!==values['expected-sha256'].toUpperCase())throw Error('Checksum do APK não coincide com o publicado/verificado.');
 const sign=execFileSync(values.apksigner,['verify','--print-certs',values.apk],{encoding:'utf8'});
 const certs=Array.from(sign.matchAll(/^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})\s*$/gmi),x=>x[1].toUpperCase());
 if(certs.length!==1)throw Error('APK deve ter um único assinante esperado.');
 const info=execFileSync(values.aapt,['dump','badging',values.apk],{encoding:'utf8'}).match(/^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'/m);
 if(!info)throw Error('Não consegui validar pacote e versão no APK.');
 const m=buildManifest({packageName:info[1],versionCode:Number(info[2]),versionName:info[3],apkUrl:values.url,sha256,signerSha256:certs[0],publishedAt:values['published-at']});
 // Emit only after verifying all checks. Caller decides whether and when to publish.
 process.stdout.write(JSON.stringify(m,null,2)+'\n');
}
if(process.argv[1]===fileURLToPath(import.meta.url)){main().catch(e=>{console.error(e.message);process.exitCode=1;});}
