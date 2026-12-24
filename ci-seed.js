(()=>{const s=JSON.parse(localStorage.getItem('myaccounts.v2'));
const base=s.sections[0];const extra=[];for(let i=0;i<14;i++)extra.push(Object.assign({},base,{id:'xs'+i,name:'قسم '+(i+1),folders:[]}));
s.sections=s.sections.concat(extra);s.records=[];
for(const sec of [base,extra[0]]){for(let i=0;i<30;i++){const f={};sec.fields.forEach(x=>f[x.id]=x.type==='image'?'':'4111 1111 1111 1111');s.records.push({id:sec.id+'r'+i,sectionId:sec.id,title:'حساب '+(i+1),folder:'',values:f,createdAt:Date.now()+i})}}
localStorage.setItem('myaccounts.v2',JSON.stringify(s));return s.sections.length+' sections, '+s.records.length+' cards'})()
