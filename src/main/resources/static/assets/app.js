const $=s=>document.querySelector(s);const tokenKey='edusystem.token';let token=sessionStorage.getItem(tokenKey),catalogPage=1,recordsPage=1,activeTab='home',profileGradePage=1,homeProfile=null;
async function request(path,options={}){const headers={'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})};const res=await fetch(path,{...options,headers:{...headers,...options.headers}});const body=await res.json().catch(()=>({message:'服务返回了无效响应'}));if(!res.ok){if(res.status===401){logout(false)}throw Error(body.message||`请求失败 (${res.status})`)}return body.data}
function notify(text,error=false){const el=$('#app-message');el.textContent=text;el.classList.toggle('error',error);el.classList.add('shown');setTimeout(()=>el.classList.remove('shown'),4500)}
function showApp(profile){if(profile.role==='teacher'){location.href='/teacher.html';return}if(profile.role==='admin'){location.href='/admin.html';return}if(profile.role!=='student'){logout(false);$('#message').textContent='该账号为'+(({teacher:'教师',admin:'管理员'})[profile.role]||profile.role)+'账号，不能进入学生模块。';return}$('#login-view').classList.add('hidden');$('#app-view').classList.remove('hidden');$('#user').textContent=profile.username;const chip=$('#role-chip');chip.classList.remove('hidden','admin','teacher','student');chip.classList.add('student');$('#role-name').textContent='学生';$('#logout').classList.remove('hidden');loadHome()}
async function login(username,password){const d=await request('/auth/login',{method:'POST',body:JSON.stringify({username,password})});token=d.token;sessionStorage.setItem(tokenKey,token);const p=await request('/auth/profile');showApp(p)}
async function logout(callApi=true){if(callApi&&token)try{await request('/auth/logout',{method:'POST'})}catch{}token=null;sessionStorage.removeItem(tokenKey);$('#login-view').classList.remove('hidden');$('#app-view').classList.add('hidden');$('#user').textContent='';$('#logout').classList.add('hidden');$('#role-chip').classList.add('hidden')}
const COURSE_CATS={'专业必修':['专业必修','type-theory'],'专业选修':['专业选修','type-lab'],'通识必修':['通识必修','type-politics'],'通识选修':['通识选修','type-elective']};
function courseCat(v){const t=COURSE_CATS[v];return t?{label:t[0],cls:t[1]}:{label:v||'课程',cls:'type-theory'}}
function query(form,page){const data=new FormData(form),p=new URLSearchParams({page:String(page),pageSize:'20'});for(const[k,v]of data)if(String(v).trim())p.set(k,String(v).trim());return p}
async function loadCatalog(){const q=query($('#filters'),catalogPage);$('#catalog').innerHTML='<tr><td colspan="8" class="empty">加载中…</td></tr>';$('#catalog-empty').classList.add('hidden');try{const d=await request(`/student/teaching-classes?${q}`);renderCatalog(d);$('#catalog-page').textContent=`第 ${d.page} 页 · 共 ${d.total} 个教学班`;$('#catalog-prev').disabled=d.page<=1;$('#catalog-next').disabled=d.page*d.pageSize>=d.total}catch(e){notify(e.message,true)}}
async function loadRecords(){const q=query($('#record-filters'),recordsPage);$('#records').innerHTML='<tr><td colspan="8" class="empty">加载中…</td></tr>';$('#records-empty').classList.add('hidden');try{const d=await request(`/student/enrollments?${q}`);renderRecords(d);$('#records-page').textContent=`第 ${d.page} 页 · 共 ${d.total} 条记录`;$('#records-prev').disabled=d.page<=1;$('#records-next').disabled=d.page*d.pageSize>=d.total}catch(e){notify(e.message,true)}}
function renderCatalog(d){const body=$('#catalog');body.innerHTML='';const items=d.items||[];$('#catalog-empty').classList.toggle('hidden',items.length>0);for(const r of items){const row=Array.isArray(r)?{id:r[0],classNo:r[1],courseNo:r[2],course:r[3],credits:r[4],year:r[6],term:r[7],max:r[8],enrolled:r[9],selected:Number(r[10])>0,teacher:r[11],schedule:r[12]}:r;const id=row.teachingClassId||row.id||row.teaching_class_id;const selected=row.selected===true||row.selected===1||row.selected==='1';const _en=Number(row.enrolled??row[9]??0),_mx=Number(row.maxStudents||row.max||row.max_students||row[8]||0),_full=!selected&&_mx>0&&_en>=_mx;const tr=document.createElement('tr');tr.innerHTML=`<td><b>${esc(row.courseName||row.course||row.course_name||row[3]||'课程')}</b><small>${esc(row.courseNo||row.course_no||row[2]||'')}</small></td><td>${esc(row.teachingClassNo||row.classNo||row.teaching_class_no||row[1]||'')}<small>ID ${esc(id||row[0]||'')}</small></td><td>${esc(row.academicYear||row.year||row.academic_year||row[6]||'')} / ${esc(row.term||row[7]||'')}</td><td>${esc(row.credits??row[4]??'—')}</td><td>${esc(row.teacher||row[11]||'待分配')}</td><td>${esc(row.schedule||row[12]||'待排课')}</td><td>${esc(row.enrolled??row[9]??0)} / ${esc(row.maxStudents||row.max||row.max_students||row[8]||'—')}</td><td><button class="mini ${selected?'selected':''}" ${(selected||_full)?'disabled':'data-enroll="'+esc(id||row[0])+'"'}>${selected?'已选':(_full?'已满':'选这门')}</button></td>`;body.append(tr)}body.querySelectorAll('[data-enroll]').forEach(b=>b.onclick=async()=>{b.disabled=true;try{await request('/student/enrollments',{method:'POST',body:JSON.stringify({teachingClassId:Number(b.dataset.enroll)})});notify('选课成功');await Promise.all([loadCatalog(),loadData('schedule')])}catch(e){notify(e.message,true);b.disabled=false}})}
function renderRecords(d){const body=$('#records');body.innerHTML='';$('#records-empty').classList.toggle('hidden',d.items.length>0);for(const r of d.items){const row=Array.isArray(r)?{id:r[0],time:r[1],classId:r[2],classNo:r[3],year:r[4],term:r[5],courseNo:r[6],course:r[7],credits:r[8],teacher:r[9],schedule:r[10]}:r;const id=row.enrollmentId||row.id||row.enrollment_id;const tr=document.createElement('tr');tr.innerHTML=`<td><b>${esc(row.courseName||row.course||row.course_name||'课程')}</b><small>${esc(row.courseNo||row.course_no||'')}</small></td><td>${esc(row.teachingClassNo||row.classNo||row.teaching_class_no||'')}<small>ID ${esc(row.teachingClassId||row.classId||row.teaching_class_id||'')}</small></td><td>${esc(row.academicYear||row.year||row.academic_year||'')} / ${esc(row.term||'')}</td><td>${esc(row.credits??'—')}</td><td>${esc(row.teacher||'待分配')}</td><td>${esc(row.schedule||'待排课')}</td><td>${esc(row.enrolledAt||row.time||row.enrolled_at||'')}</td><td><button class="mini danger" data-drop="${esc(id)}">退课</button></td>`;body.append(tr)}body.querySelectorAll('[data-drop]').forEach(b=>b.onclick=async()=>{if(!confirm('确认退选这门课程？'))return;b.disabled=true;try{await request(`/student/enrollments/${b.dataset.drop}`,{method:'DELETE'});notify('退课成功');await Promise.all([loadCatalog(),loadRecords()])}catch(e){notify(e.message,true);b.disabled=false}})}
function esc(v){return String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
$('#login').onsubmit=async e=>{e.preventDefault();const m=$('#message');m.textContent='正在验证账号…';try{const f=new FormData(e.currentTarget);await login(f.get('username'),f.get('password'))}catch(err){m.textContent=err.message}};
$('#logout').onclick=()=>logout();$('#side-logout').onclick=()=>logout();$('#filters').onsubmit=e=>{e.preventDefault();catalogPage=1;loadCatalog()};$('#record-filters').onsubmit=e=>{e.preventDefault();recordsPage=1;loadRecords()};$('#catalog-prev').onclick=()=>{if(catalogPage>1){catalogPage--;loadCatalog()}};$('#catalog-next').onclick=()=>{catalogPage++;loadCatalog()};$('#records-prev').onclick=()=>{if(recordsPage>1){recordsPage--;loadRecords()}};$('#records-next').onclick=()=>{recordsPage++;loadRecords()};document.querySelectorAll('.side-link[data-view]').forEach(b=>b.onclick=()=>{document.querySelectorAll('.side-link').forEach(x=>x.classList.toggle('active',x===b));const v=b.dataset.view;$('#catalog-panel').classList.toggle('hidden',v!=='catalog');$('#enrollments-panel').classList.toggle('hidden',v!=='enrollments');$('#home-panel').classList.toggle('hidden',v!=='home');const isData=['schedule','exams','grades'].includes(v);$('#data-panel').classList.toggle('hidden',!isData);if(v==='catalog')loadCatalog();if(v==='enrollments')loadRecords();if(v==='home')loadHome();if(isData){const titles={schedule:'个人课表',exams:'考试安排',grades:'成绩查询'};$('#data-title').textContent=titles[v]||'';$('#data-filters').classList.remove('hidden');$('#data-keyword').placeholder=v==='exams'?'请输入考试名称':'请输入课程名';$('#type-legend').classList.toggle('hidden',v!=='schedule');loadData(v)}});
let currentDataView='schedule',selectedWeek=null,termMeta={academicYear:'2026-2027',term:1,currentWeek:1};const TERM_START=new Date('2026-09-07T00:00:00');termMeta.currentWeek=Math.max(1,Math.floor((Date.now()-TERM_START.getTime())/604800000)+1);async function loadData(v){currentDataView=v;const paths={schedule:'/student/schedule',exams:'/student/exams',grades:'/student/grades',profile:'/student/profile'};const q=new URLSearchParams({page:'1',pageSize:'100'});if(v!=='profile'){const kw=$('#data-keyword').value.trim();if(kw)q.set(v==='exams'?'examName':'keyword',kw);if(v==='schedule'){const w=selectedWeek||termMeta.currentWeek;if(w)q.set('week',String(w))}}if(v!=='profile'){$('#data-body').innerHTML='<tr><td colspan="8" class="empty">加载中…</td></tr>';$('#data-empty').classList.add('hidden')}try{const d=await request(paths[v]+(v==='profile'?'':'?'+q));if(v==='profile'){$('#data-table').classList.remove('timetable');renderProfile(d.profile,d.grades,d.overallGpa);renderStatus(v,d);return}const items=d.items||[];if(v==='schedule'){if(d.academicYear)termMeta={academicYear:d.academicYear,term:d.term,currentWeek:d.currentWeek};if(!selectedWeek)selectedWeek=d.currentWeek;$('#data-table').classList.add('timetable');renderTimetable(d.timetable||items,d.studentInfo,selectedWeek);renderStatus(v,d);return}$('#data-table').classList.remove('timetable');renderStatus(v,d);const defs={exams:{head:['考试名称','考试类型','学年','学期','日期','开始时间','结束时间','考场','座位'],idx:[2,3,4,5,6,7,8,9,10]},grades:{head:['课程号','课程名称','教学班','学年','学期','学分','平时成绩','期中成绩','期末成绩','总成绩','绩点'],idx:[4,5,1,2,3,6,7,8,9,10,11]}}[v];$('#data-head').innerHTML='<tr>'+defs.head.map(x=>`<th>${x}</th>`).join('')+'</tr>';$('#data-body').innerHTML=items.map(r=>'<tr>'+defs.idx.map(i=>`<td>${esc(r[i]??'—')}</td>`).join('')+'</tr>').join('');$('#data-empty').classList.toggle('hidden',items.length>0)}catch(e){notify(e.message,true)}}
function renderStatus(v,d){const el=$('#view-status');if(!el)return;if(v==='profile'){el.classList.add('hidden');return}el.classList.remove('hidden');if(d&&d.academicYear)termMeta={academicYear:d.academicYear,term:d.term,currentWeek:d.currentWeek};if(v==='schedule'){const w=selectedWeek||termMeta.currentWeek;el.innerHTML=`<span class="term-tag">${termMeta.academicYear} 学年 · 第 ${termMeta.term} 学期</span><span class="week-nav"><button type="button" data-wp>◀</button><b>第 ${w} 周</b><button type="button" data-wn>▶</button><em>← → 键切换周次</em></span>`;el.querySelector('[data-wp]').onclick=()=>changeWeek(-1);el.querySelector('[data-wn]').onclick=()=>changeWeek(1)}else{el.innerHTML=`<span class="term-tag">当前：${termMeta.academicYear} 学年 · 第 ${termMeta.term} 学期</span>`}}
function changeWeek(delta){if(currentDataView!=='schedule')return;const cur=selectedWeek||termMeta.currentWeek,next=Math.min(30,Math.max(1,cur+delta));if(next===cur)return;selectedWeek=next;loadData('schedule')}
document.addEventListener('keydown',e=>{if(currentDataView!=='schedule')return;const tag=(e.target&&e.target.tagName||'').toLowerCase();if(tag==='input'||tag==='select'||tag==='textarea')return;if(e.key==='ArrowLeft'){e.preventDefault();changeWeek(-1)}else if(e.key==='ArrowRight'){e.preventDefault();changeWeek(1)}});
function renderTimetable(items,studentInfo,currentWeek){const days=['星期一','星期二','星期三','星期四','星期五','星期六','星期日'];const slots=Array.from({length:14},(_,i)=>i+1);const times=['08:00-08:45','08:55-09:40','10:00-10:45','10:55-11:40','12:10-12:55','13:05-13:50','14:00-14:45','14:55-15:40','15:50-16:35','16:55-17:40','17:50-18:35','19:20-20:05','20:15-21:00','21:10-21:55'];const occupied=slots.map(()=>Array(7).fill(null));for(const c of items){const d=Number(c.weekday)-1,sp=Number(c.startPeriod),ep=Number(c.endPeriod);if(d<0||d>6||sp<1||ep>14)continue;for(let p=sp;p<=ep;p++)occupied[p-1][d]=p===sp?{course:c,rowspan:ep-sp+1}:false}$('#data-head').innerHTML='<tr><th>节次 / 时间</th>'+days.map(x=>'<th>'+x+'</th>').join('')+'</tr>';$('#data-body').innerHTML=slots.map((p,i)=>'<tr><th>'+p+'<br><small>'+times[i]+'</small></th>'+days.map((_,d)=>{const cell=occupied[i][d];if(cell===false)return '';if(!cell)return '<td></td>';const c=cell.course,t=courseCat(c.courseCategory);return '<td rowspan="'+cell.rowspan+'" class="schedule-cell '+t.cls+'"><span class="type-badge">'+esc(t.label)+'</span><b>'+esc(c.courseName)+'</b><small>'+esc(c.teacher)+' · '+esc(c.classroom)+'</small><small>'+esc(c.weeksText)+' · '+esc(c.className)+'</small><small>'+esc(c.startTime)+'-'+esc(c.endTime)+' · '+esc(c.credits)+' 学分</small></td>'}).join('')+'</tr>').join('');$('#data-empty').classList.toggle('hidden',items.length>0)}function renderProfile(r,grades,overallGpa){const labels=[['学号',r[1]],['姓名',r[2]],['性别',r[3]],['联系电话',r[4]],['入学年份',r[5]],['行政班',r[6]],['学籍状态',r[7]],['专业编号',r[8]],['专业名称',r[9]],['院系编号',r[10]],['院系名称',r[11]]];const fields='<div class="profile-grid">'+labels.map(([k,v])=>`<div class="profile-field"><b>${k}</b><span>${esc(v??'—')}</span></div>`).join('')+'</div>';let gpa='',gradePages=1;if(grades&&grades.length){const per=6;gradePages=Math.max(1,Math.ceil(grades.length/per));if(profileGradePage>gradePages)profileGradePage=gradePages;const shown=grades.slice((profileGradePage-1)*per,profileGradePage*per);gpa='<div class="gpa-block"><div class="gpa-head"><h3>全部科目绩点</h3><div class="gpa-total">加权平均绩点 <b>'+(overallGpa!=null?Number(overallGpa).toFixed(2):'—')+'</b></div></div><div class="table-wrap"><table class="gpa-table"><thead><tr><th>课程</th><th>学年 / 学期</th><th>学分</th><th>总评</th><th>绩点</th></tr></thead><tbody>'+shown.map(g=>`<tr><td><b>${esc(g.courseName)}</b><small>${esc(g.courseNo)}</small></td><td>${esc(g.academicYear)} / 第 ${esc(g.term)} 学期</td><td>${g.credits==null?'—':esc(g.credits)}</td><td>${g.totalScore==null?'—':esc(g.totalScore)}</td><td>${g.gradePoint==null?'—':esc(g.gradePoint)}</td></tr>`).join('')+'</tbody></table></div><div class="pager"><button type="button" class="ghost" data-gpa-prev>上一页</button><span>第 '+profileGradePage+' / '+gradePages+' 页 · 共 '+grades.length+' 条</span><button type="button" class="ghost" data-gpa-next>下一页</button></div></div>'}else{gpa='<div class="empty">暂无成绩记录</div>'}$('#data-head').innerHTML='';$('#data-body').innerHTML='<tr><td colspan="2"><div class="profile-wrap">'+fields+gpa+'</div></td></tr>';$('#data-empty').classList.add('hidden');const gPrev=$('#data-body [data-gpa-prev]'),gNext=$('#data-body [data-gpa-next]');if(gPrev){gPrev.disabled=profileGradePage<=1;gNext.disabled=profileGradePage>=gradePages;gPrev.onclick=()=>{profileGradePage--;renderProfile(r,grades,overallGpa)};gNext.onclick=()=>{profileGradePage++;renderProfile(r,grades,overallGpa)}}}
$('#data-filters').onsubmit=e=>{e.preventDefault();loadData(currentDataView)};
function renderMiniCal(examDates){
  const el=$('#home-cal');if(!el)return;
  const now=new Date();const y=now.getFullYear(),m=now.getMonth();
  const monthNames=['一月','二月','三月','四月','五月','六月','七月','八月','九月','十月','十一月','十二月'];
  const first=new Date(y,m,1);let startDow=first.getDay();startDow=startDow===0?6:startDow-1;
  const daysInMonth=new Date(y,m+1,0).getDate();const prevDays=new Date(y,m,0).getDate();
  const examSet=new Set();
  for(const d of(examDates||[])){const dt=new Date(d);if(dt.getFullYear()===y&&dt.getMonth()===m)examSet.add(dt.getDate())}
  const labels=['一','二','三','四','五','六','日'];
  let html=`<div class="mini-cal__title">${y} 年 ${monthNames[m]}</div><div class="mini-cal__grid">`;
  for(const l of labels)html+=`<div class="mini-cal__dow${(l==='六'||l==='日')?' weekend':''}">${l}</div>`;
  const totalRows=Math.ceil((startDow+daysInMonth)/7);
  let n=1-startDow;
  for(let r=0;r<totalRows;r++){
    for(let c=0;c<7;c++){
      const d=n;let cls='mini-cal__day',num,realMonth=m;
      if(d<1){num=prevDays+d;realMonth=m-1;cls+=' other'}
      else if(d>daysInMonth){num=d-daysInMonth;realMonth=m+1;cls+=' other'}
      else{num=d}
      if(realMonth===m&&d===now.getDate())cls+=' today';
      if(realMonth===m&&examSet.has(num))cls+=' has-exam';
      html+=`<div class="${cls}">${num}</div>`;
      n++;
    }
  }
  html+='</div>';el.innerHTML=html;
}
function renderHomeProfile(r){
  const g=r[3]==='male'?'男':r[3]==='female'?'女':r[3];
  $('#home-profile-body').innerHTML=`<div class="profile-brief"><div class="profile-brief__avatar">${esc((r[2]||'学').charAt(0))}</div><div class="profile-brief__meta"><div class="profile-brief__name">${esc(r[2]||'—')}</div><div class="profile-brief__sub">学生 · ${esc(r[9]||'—')}${r[6]?' · '+esc(r[6]):''}</div><div class="profile-brief__no">学号：${esc(r[1]||'—')}${g?' · '+esc(g):''}</div></div></div>`;
}
function renderHomeExams(items){
  const box=$('#home-exams-body');if(!items||!items.length){box.innerHTML='<div class="home-list__empty">暂无考试安排</div>';return}
  box.innerHTML=items.slice(0,5).map(r=>`<div class="home-list__item"><b>${esc(r[2])}</b><small>${esc(r[3]||'')} · ${esc(r[6]||'')} ${esc(r[7]||'')}-${esc(r[8]||'')}</small><small>考场：${esc(r[9]||'—')}${r[10]?' · 座位 '+esc(r[10]):''}</small></div>`).join('');
}
function renderHomeSchedule(items,currentWeek){
  const box=$('#home-sched-body');
  const today=new Date();let dow=today.getDay();dow=dow===0?7:dow;
  const dayNames=['','周一','周二','周三','周四','周五','周六','周日'];
  $('#home-sched-title').textContent=`今日课表（${dayNames[dow]}）`;
  const wk=Number(currentWeek)||1;
  const todays=(items||[]).filter(c=>Number(c.weekday)===dow&&Number(c.startWeek)<=wk&&wk<=Number(c.endWeek)).sort((a,b)=>Number(a.startPeriod)-Number(b.startPeriod));
  if(!todays.length){box.innerHTML='<div class="home-list__empty">今日无课，享受空闲时光～</div>';return}
  box.innerHTML=todays.slice(0,5).map(c=>`<div class="home-list__item"><b>${esc(c.courseName)}</b><small>第 ${esc(c.startPeriod)}-${esc(c.endPeriod)} 节 · ${esc(c.startTime||'')}-${esc(c.endTime||'')}</small><small>${esc(c.classroom||'')} · ${esc(c.teacher||'')}</small></div>`).join('');
}
async function loadHome(){
  renderMiniCal([]);
  const [pRes,eRes,sRes]=await Promise.allSettled([request('/student/profile'),request('/student/exams?page=1&pageSize=20'),request('/student/schedule?page=1&pageSize=100')]);
  if(pRes.status==='fulfilled'){homeProfile=pRes.value.profile;renderHomeProfile(homeProfile)}
  else $('#home-profile-body').innerHTML='<span class="muted">个人信息加载失败</span>';
  const examItems=eRes.status==='fulfilled'?(eRes.value.items||[]):[];
  if(eRes.status==='fulfilled')renderHomeExams(examItems);else $('#home-exams-body').innerHTML='<div class="home-list__empty">考试加载失败</div>';
  const sched=sRes.status==='fulfilled'?sRes.value:null;
  if(sched){renderHomeSchedule(sched.timetable||[],sched.currentWeek);$('#home-term-tag').textContent=`${sched.academicYear} 学年 · 第 ${sched.term} 学期 · 第 ${sched.currentWeek} 周`}
  renderMiniCal(examItems.map(x=>String(x[6])).filter(Boolean));
}
function openProfileModal(){
  const r=homeProfile;if(!r){notify('个人信息尚未加载');return}
  const gender=r[3]==='male'?'男':r[3]==='female'?'女':r[3];
  const labels=[['学号',r[1]],['姓名',r[2]],['性别',gender],['联系电话',r[4]],['入学年份',r[5]],['行政班',r[6]],['学籍状态',r[7]],['专业编号',r[8]],['专业名称',r[9]],['院系编号',r[10]],['院系名称',r[11]]];
  const fields='<div class="profile-grid">'+labels.map(([k,v])=>`<div class="profile-field"><b>${k}</b><span>${esc(v??'—')}</span></div>`).join('')+'</div>';
  $('#profile-modal-body').innerHTML=fields;
  $('#profile-modal').classList.remove('hidden');
}
function closeProfileModal(){$('#profile-modal').classList.add('hidden')}
function bindCard(sel,fn){const el=$(sel);if(!el)return;el.addEventListener('click',fn);el.addEventListener('keydown',e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();fn()}})}
bindCard('#home-profile',openProfileModal);
bindCard('#home-exams',()=>{const b=document.querySelector('.side-link[data-view="exams"]');if(b)b.click()});
bindCard('#home-sched',()=>{const b=document.querySelector('.side-link[data-view="schedule"]');if(b)b.click()});
$('#profile-modal-close').onclick=closeProfileModal;
$('#profile-modal').addEventListener('click',e=>{if(e.target.id==='profile-modal')closeProfileModal()});
document.addEventListener('keydown',e=>{if(e.key==='Escape')closeProfileModal()});
if(token)request('/auth/profile').then(showApp).catch(()=>logout(false));








