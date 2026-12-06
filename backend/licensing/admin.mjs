export const ownerDashboardHtml = String.raw`<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#102b35"><title>Svanam SOFTS | Licence Console</title>
<style>
:root{font-family:Inter,ui-sans-serif,system-ui,-apple-system,"Segoe UI",sans-serif;color:#14252b;background:#f3f6f7;font-synthesis:none}
*{box-sizing:border-box}body{margin:0}header{background:#102b35;color:#fff;padding:22px max(20px,calc((100vw - 1120px)/2));display:flex;align-items:center;justify-content:space-between;gap:16px}
.brand{font-weight:800;letter-spacing:.08em}.brand small{display:block;font-size:11px;font-weight:500;letter-spacing:.16em;color:#9bc3c8;margin-top:4px}
main{width:min(1120px,calc(100% - 32px));margin:28px auto}.panel{background:#fff;border:1px solid #dce5e8;border-radius:16px;padding:22px;box-shadow:0 8px 28px #102b3509}
h1{font-size:25px;margin:0 0 8px}h2{font-size:18px;margin:0 0 16px}p{color:#5c6e74;line-height:1.5}.muted{color:#6d7c81;font-size:13px}
input,select,textarea{width:100%;padding:12px;border:1px solid #cbd8dc;border-radius:9px;font:inherit;background:#fff;color:#14252b}
textarea{min-height:76px;resize:vertical}label{display:block;font-weight:650;font-size:13px;margin:14px 0 6px}
button{border:0;border-radius:9px;padding:11px 15px;background:#146b68;color:white;font:inherit;font-weight:700;cursor:pointer}
button.secondary{background:#e8eff0;color:#17363d}button.danger{background:#9b3c3c}button:disabled{opacity:.55;cursor:wait}
.top-actions{display:flex;align-items:center;gap:10px}.grid{display:grid;grid-template-columns:1.3fr .7fr;gap:16px}.stats{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin:18px 0}.stat{background:#f4f8f8;border-radius:12px;padding:14px}.stat strong{display:block;font-size:23px;color:#123b43}.stat span{font-size:12px;color:#65777d}
.search{display:flex;gap:10px}.search input{flex:1}.table-wrap{overflow:auto}table{width:100%;border-collapse:collapse;font-size:14px}th,td{text-align:left;padding:12px 9px;border-bottom:1px solid #e8edef;white-space:nowrap}th{font-size:11px;text-transform:uppercase;letter-spacing:.06em;color:#718188}
tr.selected{background:#eef7f6}.clinic{color:#126b67;font-weight:700;cursor:pointer;background:none;padding:0}.pill{display:inline-block;border-radius:99px;padding:4px 9px;font-size:11px;font-weight:800;background:#e6f4ee;color:#176344}.pill.expired,.pill.suspended{background:#fcebea;color:#a13a36}.pill.paid{background:#e8efff;color:#3454a1}
.actions{display:grid;grid-template-columns:1fr 1fr;gap:10px}.actions button{width:100%}.notice{padding:12px;border-radius:10px;background:#f1f6f7;color:#52666d;font-size:13px}
#login{max-width:440px;margin:8vh auto}#app[hidden],#login[hidden]{display:none!important}
#message{min-height:22px;font-size:13px;color:#a13a36}#message.ok{color:#176344}.audit{font-size:13px}.audit li{padding:10px 0;border-bottom:1px solid #edf1f2}
footer{text-align:center;padding:26px;color:#849398;font-size:12px}
@media(max-width:760px){.grid{grid-template-columns:1fr}.stats{grid-template-columns:1fr 1fr}.search{flex-direction:column}header{align-items:flex-start}.actions{grid-template-columns:1fr 1fr}}
</style></head>
<body>
<header><div class="brand">SVANAM SOFTS<small>DOCTOR APPOINTMENT · LICENCE CONSOLE</small></div><div class="top-actions"><span id="signed" class="muted" style="color:#c4d5d9">Secure owner access</span><button id="logout" class="secondary" hidden>Sign out</button></div></header>
<main>
<section id="login" class="panel" hidden><h1>Owner sign in</h1><p>Enter your private Svanam SOFTS owner key. It is sent directly to the secure Worker and is never saved in this page.</p>
<form id="loginForm"><label for="ownerKey">Private owner key</label><input id="ownerKey" name="ownerKey" type="password" autocomplete="current-password" required minlength="24"><button style="width:100%;margin-top:18px" type="submit">Sign in securely</button></form><p id="loginMessage" role="status"></p><p class="muted">Your session expires automatically after 8 hours. Sign out when finished.</p></section>
<section id="app" hidden>
<div class="stats"><div class="stat"><strong id="total">—</strong><span>Clinics in directory</span></div><div class="stat"><strong id="trials">—</strong><span>Active trials</span></div><div class="stat"><strong id="expired">—</strong><span>Expired licences</span></div></div>
<div class="grid"><section class="panel"><h2>Clinic licences</h2><div class="search"><input id="query" placeholder="Search clinic, mobile or Clinic ID"><button id="search">Search clinics</button><button id="refresh" class="secondary">Refresh</button></div><label style="display:flex;align-items:center;gap:8px;font-weight:500;margin:10px 0"><input id="showDiagnostics" type="checkbox" style="width:auto"> Show diagnostic test records</label><p class="muted">Showing up to 50 recently updated clinics. Diagnostic smoke-test records are hidden by default and are never deleted.</p><div class="table-wrap"><table><thead><tr><th>Clinic / mobile</th><th>Clinic ID</th><th>Status</th><th>Expiry (UTC)</th><th>Days left</th></tr></thead><tbody id="clinics"><tr><td colspan="5">Loading…</td></tr></tbody></table></div></section>
<section class="panel"><h2>Selected clinic</h2><p id="empty">Select a clinic from the directory.</p><div id="details" hidden><p class="muted">Clinic identifier</p><strong id="clinicId"></strong><p><strong>Clinic / business:</strong> <span id="clinicName">—</span><br><strong>Mobile:</strong> <span id="contactNumber">—</span><br><strong>Location:</strong> <span id="location">—</span></p><div class="stats" style="grid-template-columns:1fr 1fr"><div class="stat"><strong id="status">—</strong><span>Current status</span></div><div class="stat"><strong id="days">—</strong><span>Days remaining</span></div></div><p>Expiry: <strong id="expiryDate">—</strong></p>
<label for="reason">Reason for this action (required)</label><textarea id="reason" maxlength="500" placeholder="Example: Customer requested additional evaluation time"></textarea>
<div class="actions" style="margin-top:12px"><button data-days="7">Add 7 days</button><button data-days="15">Add 15 days</button><button data-days="30">Add 30 days</button><button data-days="60">Add 60 days</button></div>
<button id="activate" style="width:100%;margin-top:10px">Activate paid licence</button><p class="notice" style="margin-top:12px">Every extension and paid activation is recorded in the clinic audit history. Confirm the clinic ID and reason before applying.</p>
<h2 style="margin-top:22px">Action history</h2><ul id="audit" class="audit" style="list-style:none;padding:0;margin:0"></ul></div></section></div>
<p id="message" role="status" aria-live="polite"></p></section>
</main><footer>SVANAM SOFTS · Secure clinic licence administration</footer>
<script>
(() => {
 const $=id=>document.getElementById(id);let selected=null;
 const message=(text,ok=false)=>{$('message').textContent=text;$('message').className=ok?'ok':''};
 const api=async(path,options={})=>{const response=await fetch(path,{credentials:'same-origin',cache:'no-store',...options,headers:{'content-type':'application/json',...(options.headers||{})}});const data=await response.json().catch(()=>({}));if(!response.ok)throw new Error(data.error||'Request failed ('+response.status+')');return data};
 const escapeHtml=value=>String(value??'').replace(/[&<>\"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;'}[c]));
 const date=value=>value?new Date(value).toLocaleString(undefined,{timeZone:'UTC',dateStyle:'medium',timeStyle:'short'})+' UTC':'—';
 const pill=status=>'<span class="pill '+String(status).toLowerCase()+'">'+status+'</span>';
 async function load(){const includeDiagnostics=$('showDiagnostics').checked?'&includeDiagnostics=true':'';const data=await api('/v1/owner/clinics?q='+encodeURIComponent($('query').value.trim())+'&limit=50'+includeDiagnostics);const rows=data.clinics||[];$('total').textContent=data.count;$('trials').textContent=rows.filter(x=>x.status==='TRIAL').length;$('expired').textContent=rows.filter(x=>x.status==='EXPIRED').length;$('clinics').innerHTML=rows.length?rows.map(x=>'<tr class="'+(selected===x.clinicId?'selected':'')+'"><td><strong>'+escapeHtml(x.clinicName||'Name not provided')+'</strong><br><span class="muted">'+escapeHtml(x.contactNumber||'Mobile not provided')+'</span></td><td><button class="clinic" data-id="'+encodeURIComponent(x.clinicId)+'">'+escapeHtml(x.clinicId)+'</button></td><td>'+pill(x.status)+'</td><td>'+date(x.expiresAt)+'</td><td>'+x.daysRemaining+'</td></tr>').join(''):'<tr><td colspan="5">No clinics found.</td></tr>';$('clinics').querySelectorAll('[data-id]').forEach(b=>b.addEventListener('click',()=>choose(decodeURIComponent(b.dataset.id))));}
 async function choose(id){selected=id;$('empty').hidden=true;$('details').hidden=false;$('clinicId').textContent=id;$('reason').value='';await Promise.all([loadDetails(),loadAudit()]);}
 async function loadDetails(){const x=await api('/v1/owner/clinics/status?clinicId='+encodeURIComponent(selected));$('status').innerHTML=pill(x.status);$('days').textContent=x.daysRemaining??'—';$('expiryDate').textContent=date(x.expiresAt);$('clinicName').textContent=x.clinicName||'Not provided';$('contactNumber').textContent=x.contactNumber||'Not provided';$('location').textContent=x.location||'Not provided';}
 async function loadAudit(){const x=await api('/v1/owner/clinics/audit?clinicId='+encodeURIComponent(selected));$('audit').innerHTML=(x.audit||[]).length?x.audit.map(a=>'<li><strong>'+a.action+'</strong> · '+(a.days_added||0)+' days<br>'+date(a.occurred_at)+'<br><span class="muted">'+String(a.reason||'').replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]))+'</span></li>').join(''):'<li>No actions recorded yet.</li>';}
 async function action(path,body){if(!selected)return;const reason=$('reason').value.trim();if(!reason){message('Enter a reason before applying this action.');$('reason').focus();return;}if(!confirm('Apply this licence change to '+selected+'?'))return;try{await api(path,{method:'POST',body:JSON.stringify({...body,clinicId:selected,reason})});message('Licence updated and audit record saved.',true);await load();await loadDetails();await loadAudit();}catch(e){message(e.message);}}
 async function start(){try{const s=await api('/v1/owner/session');if(!s.authenticated){$('login').hidden=false;$('app').hidden=true;return;}$('login').hidden=true;$('app').hidden=false;$('logout').hidden=false;$('signed').textContent='Owner session active';await load();}catch(e){$('login').hidden=false;$('loginMessage').textContent=e.message;}}
 $('loginForm').addEventListener('submit',async e=>{e.preventDefault();$('loginMessage').textContent='Signing in…';try{const body=new URLSearchParams({ownerKey:$('ownerKey').value});const r=await fetch('/v1/owner/session',{method:'POST',credentials:'same-origin',headers:{'content-type':'application/x-www-form-urlencoded'},body});const d=await r.json().catch(()=>({}));if(!r.ok)throw new Error(d.error||'Sign-in failed');$('ownerKey').value='';await start();}catch(err){$('loginMessage').textContent=err.message;}});
 $('logout').addEventListener('click',async()=>{await fetch('/v1/owner/logout',{method:'POST',credentials:'same-origin'});location.reload();});
 $('search').addEventListener('click',()=>load().catch(e=>message(e.message)));$('refresh').addEventListener('click',()=>load().catch(e=>message(e.message)));$('showDiagnostics').addEventListener('change',()=>load().catch(e=>message(e.message)));$('query').addEventListener('keydown',e=>{if(e.key==='Enter')load().catch(x=>message(x.message));});
 document.querySelectorAll('[data-days]').forEach(b=>b.addEventListener('click',()=>action('/v1/owner/clinics/extend',{days:Number(b.dataset.days)})));
 $('activate').addEventListener('click',()=>action('/v1/owner/clinics/activate',{}));start();
})();
</script></body></html>`;
