const $=s=>document.querySelector(s);
const tokenKey='edusystem.token';
let token=sessionStorage.getItem(tokenKey);
let classesPage=1,rosterPage=1,examPage=1,currentView='classes',currentClass=null,editingClass=null;
let rosterItems=[];
let scheduleWeek=null,termMeta={academicYear:'2026-2027',term:1,currentWeek:1};
const PERIOD_TIMES=['08:00-08:45','08:55-09:40','10:00-10:45','10:55-11:40','12:10-12:55','13:05-13:50','14:00-14:45','14:55-15:40','15:50-16:35','16:55-17:40','17:50-18:35','19:20-20:05','20:15-21:00','21:10-21:55'];
const STATUS_TEXT={pending:'待审核',registration_open:'选课中',in_progress:'进行中',completed:'已结课',cancelled:'已取消'};
const COURSE_CATS={'专业必修':['专业必修','type-theory'],'专业选修':['专业选修','type-lab'],'通识必修':['通识必修','type-politics'],'通识选修':['通识选修','type-elective']};
function courseCat(v){const t=COURSE_CATS[v];return t?{label:t[0],cls:t[1]}:{label:v||'课程',cls:'type-theory'}}

if(!token)location.replace('/');

async function request(path,options={}){
  const headers={'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})};
  const res=await fetch(path,{...options,headers:{...headers,...options.headers}});
  const body=await res.json().catch(()=>({message:'服务返回了无效响应'}));
  if(!res.ok){if(res.status===401)logout(false);throw Error(body.message||`请求失败 (${res.status})`)}
  return body.data;
}
function notify(text,error=false){const el=$('#app-message');el.textContent=text;el.classList.toggle('error',error);el.classList.add('shown');setTimeout(()=>el.classList.remove('shown'),4500)}
function esc(v){return String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
function num(v){return v==null||v===''?'':Number(v)}
function statusBadge(status){return `<span class="status-badge ${esc(status)}">${esc(STATUS_TEXT[status]||status||'—')}</span>`}
function weightChips(r){if(r.usualWeight==null||r.midtermWeight==null||r.finalWeight==null)return '<span class="muted">未配置</span>';return `<span class="weight-chip">平时 ${num(r.usualWeight)}%</span><span class="weight-chip">期中 ${num(r.midtermWeight)}%</span><span class="weight-chip">期末 ${num(r.finalWeight)}%</span>`}

async function logout(callApi=true){
  if(callApi&&token)try{await request('/auth/logout',{method:'POST'})}catch{}
  token=null;sessionStorage.removeItem(tokenKey);location.replace('/');
}

function switchView(view){
  currentView=view;
  document.querySelectorAll('.side-link[data-view]').forEach(x=>x.classList.toggle('active',x.dataset.view===view));
  $('#classes-panel').classList.toggle('hidden',view!=='classes');
  $('#roster-panel').classList.toggle('hidden',view!=='roster');
  $('#schedule-panel').classList.toggle('hidden',view!=='schedule');
  $('#exams-panel').classList.toggle('hidden',view!=='exams');
  $('#profile-panel').classList.toggle('hidden',view!=='profile');
  $('#type-legend').classList.toggle('hidden',view!=='schedule');
  if(view==='classes')loadClasses();
  if(view==='schedule'){loadSchedule()}
  if(view==='exams')loadExams();
  if(view==='profile')loadProfile();
}

function formQuery(form,page,pageSize){
  const p=new URLSearchParams({page:String(page),pageSize:String(pageSize)});
  if(form)for(const[k,v]of new FormData(form))if(String(v).trim())p.set(k,String(v).trim());
  return p;
}

async function loadClasses(){
  const q=formQuery($('#class-filters'),classesPage,20);
  $('#class-body').innerHTML='<tr><td colspan="9" class="empty">加载中…</td></tr>';
  $('#class-empty').classList.add('hidden');
  try{
    const d=await request(`/teacher/teaching-classes?${q}`);
    renderClasses(d);
    $('#class-page').textContent=`第 ${d.page} 页 · 共 ${d.total} 个教学班`;
    $('#class-prev').disabled=d.page<=1;$('#class-next').disabled=d.page*d.pageSize>=d.total;
  }catch(e){notify(e.message,true)}
}
function renderClasses(d){
  const body=$('#class-body');body.innerHTML='';
  const items=d.items||[];
  $('#class-empty').classList.toggle('hidden',items.length>0);
  for(const r of items){
    const tr=document.createElement('tr');
    tr.innerHTML=`<td><b>${esc(r.courseName)}</b><small>${esc(r.courseNo)}</small></td>
      <td>${esc(r.teachingClassNo)}<small>ID ${esc(r.teachingClassId)}</small></td>
      <td>${esc(r.academicYear)} / 第 ${esc(r.term)} 学期</td>
      <td>${esc(num(r.credits))}</td>
      <td>${esc(r.enrolledCount)} / ${esc(r.maxStudents)}</td>
      <td>${statusBadge(r.classStatus)}</td>
      <td>${esc(r.scheduleText||'待排课')}</td>
      <td>${weightChips(r)}</td>
      <td class="roster-actions"><button class="mini" data-roster="${esc(r.teachingClassId)}">学生名单</button><button class="mini" data-weights="${esc(r.teachingClassId)}">权重</button></td>`;
    body.append(tr);
    tr.querySelector('[data-roster]').onclick=()=>openRoster(r);
    tr.querySelector('[data-weights]').onclick=()=>openWeights(r);
  }
}

function openRoster(cls){
  currentClass=cls;
  $('#roster-summary').innerHTML=`<b>${esc(cls.courseName)}</b>（${esc(cls.teachingClassNo)}）<span class="muted"> ${esc(cls.academicYear)} 学年 · 第 ${esc(cls.term)} 学期 · ${esc(cls.enrolledCount)}/${esc(cls.maxStudents)} 人</span><div style="margin-top:6px">${weightChips(cls)}</div>`;
  switchView('roster');
  loadRoster(1);
}
async function loadRoster(page){
  if(!currentClass)return;
  rosterPage=page;
  $('#roster-body').innerHTML='<tr><td colspan="9" class="empty">加载中…</td></tr>';
  $('#roster-empty').classList.add('hidden');
  try{
    const d=await request(`/teacher/teaching-classes/${currentClass.teachingClassId}/students?page=${rosterPage}&pageSize=50`);
    currentClass={...currentClass,...d.teachingClass,enrolledCount:d.total};
    renderRoster(d);
    $('#roster-page').textContent=`第 ${d.page} 页 · 共 ${d.total} 名学生`;
    $('#roster-prev').disabled=d.page<=1;$('#roster-next').disabled=d.page*d.pageSize>=d.total;
    $('#roster-summary').innerHTML=`<b>${esc(currentClass.courseName)}</b>（${esc(currentClass.teachingClassNo)}）<span class="muted"> ${esc(currentClass.academicYear)} 学年 · 第 ${esc(currentClass.term)} 学期 · ${esc(d.total)} 人</span><div style="margin-top:6px">${weightChips(currentClass)}${d.weightsConfigured?'':'<span class="muted"> · 需先设置成绩权重才能生成总评</span>'}</div>`;
  }catch(e){notify(e.message,true)}
}
function renderRoster(d){
  const body=$('#roster-body');body.innerHTML='';
  const items=d.items||[];
  rosterItems=items;
  $('#roster-empty').classList.toggle('hidden',items.length>0);
  items.forEach((r,idx)=>{
    const tr=document.createElement('tr');
    tr.dataset.idx=idx;
    tr.innerHTML=`<td>${esc(r.studentNo)}<small>${esc(r.gender==='male'?'男':r.gender==='female'?'女':'')}</small></td>
      <td><b>${esc(r.fullName)}</b></td>
      <td>${esc(r.className||'—')}</td>
      <td>${esc(r.majorName||'—')}</td>
      <td><input class="score-input" data-score="usual" type="number" min="0" max="100" step="0.01" value="${esc(num(r.usualScore))}"></td>
      <td><input class="score-input" data-score="midterm" type="number" min="0" max="100" step="0.01" value="${esc(num(r.midtermScore))}"></td>
      <td><input class="score-input" data-score="final" type="number" min="0" max="100" step="0.01" value="${esc(num(r.finalScore))}"></td>
      <td class="total-cell">${r.totalScore==null?'—':esc(num(r.totalScore))}</td>
      <td class="point-cell">${r.gradePoint==null?'—':esc(num(r.gradePoint))}</td>`;
    body.append(tr);
  });
}
$('#save-grades').onclick=saveAllGrades;
async function saveAllGrades(){
  const rows=[...$('#roster-body').querySelectorAll('tr[data-idx]')];
  if(!rows.length)return;
  const tasks=[];
  for(const tr of rows){
    const row=rosterItems[Number(tr.dataset.idx)];
    const val=k=>{const v=tr.querySelector(`[data-score="${k}"]`).value.trim();return v===''?null:Number(v)};
    const payload={usualScore:val('usual'),midtermScore:val('midterm'),finalScore:val('final')};
    for(const[k,v]of Object.entries(payload))if(v!=null&&(Number.isNaN(v)||v<0||v>100)){notify(`${row.fullName} 的成绩必须在 0–100 之间`,true);return}
    const unchanged=['usual','midterm','final'].every(k=>String(num(row[`${k}Score`]))===tr.querySelector(`[data-score="${k}"]`).value.trim());
    if(!unchanged)tasks.push({tr,row,payload});
  }
  if(!tasks.length){notify('没有需要保存的修改');return}
  const btn=$('#save-grades');btn.disabled=true;
  let ok=0;const failed=[];
  for(const t of tasks){
    try{
      const d=await request(`/teacher/grades/${t.row.enrollmentId}`,{method:'PUT',body:JSON.stringify(t.payload)});
      t.tr.querySelector('.total-cell').textContent=d.totalScore==null?'—':num(d.totalScore);
      t.tr.querySelector('.point-cell').textContent=d.gradePoint==null?'—':num(d.gradePoint);
      Object.assign(t.row,t.payload);
      ok++;
    }catch(e){failed.push(`${t.row.fullName}：${e.message}`)}
  }
  btn.disabled=false;
  if(failed.length)notify(`已保存 ${ok} 人，${failed.length} 人失败：${failed.join('；')}`,true);
  else notify(`已保存 ${ok} 名学生的成绩`);
}

function openWeights(cls){
  editingClass=cls;
  $('#weights-class').textContent=`${cls.courseName}（${cls.teachingClassNo}）`;
  $('#weights-form').usualWeight.value=num(cls.usualWeight);
  $('#weights-form').midtermWeight.value=num(cls.midtermWeight);
  $('#weights-form').finalWeight.value=num(cls.finalWeight);
  $('#weights-message').textContent='';
  $('#weights-modal').classList.remove('hidden');
}
$('#weights-cancel').onclick=()=>{$('#weights-modal').classList.add('hidden');editingClass=null};
$('#weights-form').onsubmit=async e=>{
  e.preventDefault();
  if(!editingClass)return;
  const f=new FormData(e.currentTarget);
  const u=Number(f.get('usualWeight')),m=Number(f.get('midtermWeight')),n=Number(f.get('finalWeight'));
  if([u,m,n].some(v=>Number.isNaN(v)||v<0||v>100)){$('#weights-message').textContent='三项权重必须在 0–100 之间';return}
  if(Math.abs(u+m+n-100)>0.001){$('#weights-message').textContent='三项权重合计必须为 100';return}
  try{
    await request(`/teacher/teaching-classes/${editingClass.teachingClassId}/grade-weights`,{method:'PUT',body:JSON.stringify({usualWeight:u,midtermWeight:m,finalWeight:n})});
    $('#weights-modal').classList.add('hidden');editingClass=null;
    notify('成绩权重已保存');
    if(currentView==='roster'&&currentClass)loadRoster(rosterPage);else loadClasses();
  }catch(err){$('#weights-message').textContent=err.message}
};

async function loadSchedule(week){
  if(week!=null)scheduleWeek=week;
  const q=new URLSearchParams({page:'1',pageSize:'100'});
  const kw=$('#schedule-keyword').value.trim();
  if(kw)q.set('keyword',kw);
  const w=scheduleWeek||termMeta.currentWeek;
  if(w)q.set('week',String(w));
  $('#schedule-body').innerHTML='<tr><td colspan="8" class="empty">加载中…</td></tr>';
  $('#schedule-empty').classList.add('hidden');
  try{
    const d=await request(`/teacher/schedule?${q}`);
    if(d.academicYear)termMeta={academicYear:d.academicYear,term:d.term,currentWeek:d.currentWeek};
    if(!scheduleWeek)scheduleWeek=d.currentWeek;
    const shown=Number(q.get('week'))||scheduleWeek;
    renderTimetable(d.timetable||[],shown);
    renderScheduleStatus(shown);
  }catch(e){notify(e.message,true)}
}
function renderScheduleStatus(week){
  $('#schedule-status').innerHTML=`<span class="term-tag">${esc(termMeta.academicYear)} 学年 · 第 ${esc(termMeta.term)} 学期</span><span class="week-nav"><button type="button" data-wp>◀</button><b>第 ${esc(week)} 周</b><button type="button" data-wn>▶</button><em>← → 键切换周次</em></span>`;
  $('#schedule-status [data-wp]').onclick=()=>changeWeek(-1);
  $('#schedule-status [data-wn]').onclick=()=>changeWeek(1);
}
function changeWeek(delta){
  if(currentView!=='schedule')return;
  const cur=scheduleWeek||termMeta.currentWeek,next=Math.min(30,Math.max(1,cur+delta));
  if(next!==cur)loadSchedule(next);
}
document.addEventListener('keydown',e=>{
  if(currentView!=='schedule')return;
  const tag=(e.target&&e.target.tagName||'').toLowerCase();
  if(tag==='input'||tag==='select'||tag==='textarea')return;
  if(e.key==='ArrowLeft'){e.preventDefault();changeWeek(-1)}
  else if(e.key==='ArrowRight'){e.preventDefault();changeWeek(1)}
});
function renderTimetable(items,currentWeek){
  const days=['星期一','星期二','星期三','星期四','星期五','星期六','星期日'];
  const slots=Array.from({length:14},(_,i)=>i+1);
  const occupied=slots.map(()=>Array(7).fill(null));
  for(const c of items){
    const d=Number(c.weekday)-1,sp=Number(c.startPeriod),ep=Number(c.endPeriod);
    if(d<0||d>6||sp<1||ep>14)continue;
    for(let p=sp;p<=ep;p++)occupied[p-1][d]=p===sp?{course:c,rowspan:ep-sp+1}:false;
  }
  $('#schedule-head').innerHTML='<tr><th>节次 / 时间</th>'+days.map(x=>'<th>'+x+'</th>').join('')+'</tr>';
  $('#schedule-body').innerHTML=slots.map((p,i)=>'<tr><th>'+p+'<br><small>'+PERIOD_TIMES[i]+'</small></th>'+days.map((_,d)=>{
    const cell=occupied[i][d];
    if(cell===false)return '';
    if(!cell)return '<td></td>';
    const c=cell.course,t=courseCat(c.courseCategory);
    return '<td rowspan="'+cell.rowspan+'" class="schedule-cell '+t.cls+'"><span class="type-badge">'+esc(t.label)+'</span><b>'+esc(c.courseName)+'</b><small>'+esc(c.teachingClassNo)+' · '+esc(c.classroom)+'</small><small>'+esc(c.weeksText)+'</small><small>'+esc(c.startTime)+'-'+esc(c.endTime)+' · '+esc(num(c.credits))+' 学分</small></td>';
  }).join('')+'</tr>').join('');
  $('#schedule-empty').classList.toggle('hidden',items.length>0);
}

async function loadExams(){
  const q=formQuery($('#exam-filters'),examPage,20);
  $('#exam-body').innerHTML='<tr><td colspan="9" class="empty">加载中…</td></tr>';
  $('#exam-empty').classList.add('hidden');
  try{
    const d=await request(`/teacher/exams?${q}`);
    const body=$('#exam-body');body.innerHTML='';
    const items=d.items||[];
    $('#exam-empty').classList.toggle('hidden',items.length>0);
    for(const r of items){
      const tr=document.createElement('tr');
      tr.innerHTML=`<td><b>${esc(r.examName)}</b><small>${esc(r.examNo)}</small></td>
        <td>${esc(r.examType)}</td><td>${esc(r.courseName)}</td><td>${esc(r.teachingClassNo)}</td>
        <td>${esc(r.academicYear)} / 第 ${esc(r.term)} 学期</td><td>${esc(r.examDate)}</td>
        <td>${esc(r.startTime)}-${esc(r.endTime)}</td><td>${esc(r.classroom)}</td>
        <td>${esc(r.candidateCount)} / ${esc(r.capacity)}</td>`;
      body.append(tr);
    }
    $('#exam-page').textContent=`第 ${d.page} 页 · 共 ${d.total} 场监考`;
    $('#exam-prev').disabled=d.page<=1;$('#exam-next').disabled=d.page*d.pageSize>=d.total;
  }catch(e){notify(e.message,true)}
}

async function loadProfile(){
  $('#profile-body').innerHTML='<div class="empty">加载中…</div>';
  try{
    const d=await request('/teacher/profile');
    const p=d.profile||{};
    const labels=[['工号',p.employeeNo],['姓名',p.fullName],['性别',p.gender==='male'?'男':p.gender==='female'?'女':p.gender],['职称',p.jobTitle],['专业职称',p.professionalTitle],['联系电话',p.phone],['在职状态',p.employmentStatus==='active'?'在职':'离职'],['院系编号',p.departmentNo],['院系名称',p.departmentName]];
    const fields='<div class="profile-grid">'+labels.map(([k,v])=>`<div class="profile-field"><b>${k}</b><span>${esc(v??'—')}</span></div>`).join('')+'</div>';
    const classes=(d.teachingClasses||[]);
    const list='<div class="gpa-block"><div class="gpa-head"><h3>承担的教学班</h3><div class="gpa-total">共 <b>'+classes.length+'</b> 个</div></div><div class="table-wrap"><table class="gpa-table"><thead><tr><th>课程</th><th>教学班</th><th>学年 / 学期</th><th>状态</th></tr></thead><tbody>'+classes.map(c=>`<tr><td>${esc(c.courseName)}</td><td>${esc(c.teachingClassNo)}</td><td>${esc(c.academicYear)} / 第 ${esc(c.term)} 学期</td><td>${statusBadge(c.classStatus)}</td></tr>`).join('')+'</tbody></table></div></div>';
    $('#profile-body').innerHTML='<div class="profile-wrap">'+fields+list+'</div>';
  }catch(e){notify(e.message,true)}
}

$('#class-filters').onsubmit=e=>{e.preventDefault();classesPage=1;loadClasses()};
$('#exam-filters').onsubmit=e=>{e.preventDefault();examPage=1;loadExams()};
$('#schedule-filters').onsubmit=e=>{e.preventDefault();loadSchedule()};
$('#class-prev').onclick=()=>{if(classesPage>1){classesPage--;loadClasses()}};
$('#class-next').onclick=()=>{classesPage++;loadClasses()};
$('#roster-prev').onclick=()=>{if(rosterPage>1)loadRoster(rosterPage-1)};
$('#roster-next').onclick=()=>loadRoster(rosterPage+1);
$('#roster-back').onclick=()=>{currentClass=null;switchView('classes')};
$('#open-weights').onclick=()=>{if(currentClass)openWeights(currentClass)};
$('#exam-prev').onclick=()=>{if(examPage>1){examPage--;loadExams()}};
$('#exam-next').onclick=()=>{examPage++;loadExams()};
$('#logout').onclick=()=>logout();$('#side-logout').onclick=()=>logout();
document.querySelectorAll('.side-link[data-view]').forEach(b=>b.onclick=()=>switchView(b.dataset.view));

request('/auth/profile').then(p=>{if(p.role!=='teacher'){location.replace('/');return}$('#user').textContent=p.username;const chip=$('#role-chip');chip.classList.remove('hidden','admin','teacher','student');chip.classList.add('teacher');$('#role-name').textContent='教师';$('#logout').classList.remove('hidden');$('#app-view').classList.remove('hidden');loadClasses()}).catch(()=>logout(false));
