// Local synthetic users only. No real browser profile or external API access.
const {chromium}=require('playwright')
const [port,peerPort,room]=process.argv.slice(2)
const assert=require('node:assert/strict')
const fs=require('node:fs')
const tlsDir=fs.mkdtempSync(require('node:os').tmpdir()+'/planner-browser-')
const servers=[]
async function main(){
  require('node:child_process').execFileSync('openssl',['req','-x509','-newkey','rsa:2048','-nodes','-days','1','-subj','/CN=127.0.0.1','-keyout',tlsDir+'/key','-out',tlsDir+'/cert'],{stdio:'ignore'})
  const browser=await chromium.launch({channel:'chrome',headless:true})
  try{
    const pages=[]
    for (const [user,p] of [['owner',port],['peer',peerPort]]) {
      const proxy=require('node:https').createServer({key:fs.readFileSync(tlsDir+'/key'),cert:fs.readFileSync(tlsDir+'/cert')},(_req,res)=>{
        res.setHeader("Content-Type","text/html")
        res.end('<output></output>')
      })
      proxy.on('upgrade',(req,socket,head)=>{

        const upstream=require('node:net').connect(Number(p),'127.0.0.1')
        socket.on('error',()=>upstream.destroy())
        upstream.on('error',()=>socket.destroy())
        upstream.write(req.method+' '+req.url+' HTTP/1.1'+String.fromCharCode(13,10))
        for(let i=0;i<req.rawHeaders.length;i+=2){
          upstream.write(req.rawHeaders[i]+': '+req.rawHeaders[i+1]+String.fromCharCode(13,10))
        }
        upstream.write(String.fromCharCode(13,10))
        if(head.length)upstream.write(head)
        socket.pipe(upstream).pipe(socket)
      })
      await new Promise(resolve=>proxy.listen(0,'127.0.0.1',resolve))
      servers.push(proxy)
      const root='https://127.0.0.1:'+proxy.address().port
      const context=await browser.newContext({ignoreHTTPSErrors:true})
      await context.addCookies([{name:'__Host-onmaru-session',value:user,domain:'127.0.0.1',path:'/',httpOnly:true,secure:true,sameSite:'Lax'}])
      const page=await context.newPage()
      page.on("console",msg=>console.log(msg.text()))
      await page.goto(root+'/pair')
      await page.evaluate(room=>{
        const socket=window.socket=new WebSocket('wss://'+location.host+'/api/v1/map-rooms/'+room+'/ws?planner=1')
        socket.onmessage=e=>{
          const event=JSON.parse(e.data)
          if(event.type==='PLAN_READY')window.ready=true
          if(event.type==='CURSORS')for(const c of event.payload.cursors){
            if(c.lat===35.7912)requestAnimationFrame(()=>document.querySelector('output').textContent=c.memberId)
          }
        }
      },room)
      await page.waitForFunction(()=>window.ready,null,{timeout:5000})
      pages.push(page)
    }
    await pages[0].evaluate(()=>window.socket.send(JSON.stringify({v:1,type:'CURSOR',payload:{lat:35.7912,lng:127.15}})))
    await pages[1].waitForFunction(()=>document.querySelector('output').textContent,null,{timeout:5000})
    assert.ok(await pages[1].locator('output').textContent())
    console.log('Browser pair ready + peer cursor painted')
  }finally{await browser.close(); for(const s of servers)s.close(); fs.rmSync(tlsDir,{recursive:true})}
}
main().catch(e=>{console.error(e);process.exitCode=1})
