package com.nuvio.tv.core.agent

/**
 * The page the pairing QR opens on a phone. It is the same for everybody and holds no secret: the
 * key travels after the "#", which browsers never send to a server, and only this page reads it.
 */
internal object AgentPairPage {
    fun url(host: String, port: Int, key: String) = "http://$host:$port/pair#$key"

    const val CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'"

    val HTML = """
<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="no-referrer">
<title>Connect to this TV</title><style>
:root{color-scheme:dark}body{margin:0;background:#0e1116;color:#f2f4f7;font:16px/1.5 system-ui,sans-serif}
main{max-width:520px;margin:0 auto;padding:28px 20px 48px}h1{font-size:24px;margin:0 0 6px}h2{font-size:18px;margin:32px 0 4px}
p{color:#b4bcc8;margin:0 0 14px}label{display:block;font-weight:600;margin:14px 0 6px}
input,textarea{box-sizing:border-box;width:100%;padding:12px;border:1px solid #3a4250;border-radius:10px;background:#171b22;color:inherit;font:15px/1.5 ui-monospace,monospace}
textarea{height:148px;resize:none}button{margin-top:12px;padding:12px 18px;border:0;border-radius:10px;background:#f2f4f7;color:#0e1116;font:600 16px system-ui}
output{display:block;margin-top:10px;min-height:24px;color:#b4bcc8}a{color:#9cc4ff}</style></head><body><main>
<h1>Connect to this TV</h1><p>Give these details to your script or assistant. Anyone who has the key can control this TV from your network.</p>
<label for="key">Key</label><input id="key" autocomplete="off" autocapitalize="characters" spellcheck="false" placeholder="Shown on the TV">
<label for="details">Connection details</label><textarea id="details" readonly></textarea><button id="copy">Copy details</button><output id="copied"></output>
<h2>Add a TMDB key</h2><p>Turns on cast and director pages, artwork and details. Copy the API Key from <a href="https://www.themoviedb.org/settings/api" rel="noreferrer">your TMDB account</a>. It's free.</p>
<label for="tmdb">TMDB API key</label><input id="tmdb" autocomplete="off" autocapitalize="none" spellcheck="false"><button id="save">Save to TV</button><output id="saved"></output>
</main><script>
const ${'$'}=id=>document.getElementById(id);
${'$'}('key').value=decodeURIComponent(location.hash.slice(1));history.replaceState(null,'',location.pathname);
const show=()=>{${'$'}('details').value='Nuvio Agent API\nAddress: '+location.origin+'\nKey: '+${'$'}('key').value.trim()+'\nSend with every request:\nAuthorization: Bearer '+${'$'}('key').value.trim()};
${'$'}('key').oninput=show;show();
${'$'}('copy').onclick=()=>{${'$'}('details').select();${'$'}('copied').textContent=document.execCommand('copy')?'Copied.':'Select the text above and copy it.'};
${'$'}('save').onclick=async()=>{const out=${'$'}('saved');out.textContent='Checking with TMDB…';try{
const r=await fetch('/v1/tmdb',{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+${'$'}('key').value.trim()},body:JSON.stringify({key:${'$'}('tmdb').value.trim()})});
const j=await r.json();if(r.ok){out.textContent='Saved. Open a movie or show on the TV to see it.';${'$'}('tmdb').value=''}else out.textContent=j.error.code==='unauthorized'?'That TV key is wrong. Check it on the TV.':j.error.message}
catch(e){out.textContent="Couldn't reach the TV. Check that your phone is on the same network."}};
</script></body></html>
""".trim()
}
