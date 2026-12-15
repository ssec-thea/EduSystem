/* 管理员教学与基础资料控制台 */
const $=s=>document.querySelector(s);const tokenKey='edusystem.token';let token=sessionStorage.getItem(tokenKey);
const refs={majors:[],departments:[],courses:[],teachers:[],classrooms:[],teachingClasses:[],adminClasses:[]};
const pages={courses:1,classrooms:1,teachingClasses:1,schedules:1,exams:1,teachers:1,students:1,users:1,settings:1};
let current='courses',formCtx=null;

async function request(path,options={}){
  const headers={'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})};
  const res=await fetch(path,{...options,headers:{...headers,...options.headers}});
  const body=await res.json().catch(()=>({message:'服务返回了无效响应'}));
  if(!res.ok){if(res.status===401){sessionStorage.removeItem(tokenKey);location.href='/'}throw Error(body.message||`请求失败 (${res.status})`)}
  return body.data;
}
function esc(v){return String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
function notify(text,error=false){const el=$('#app-message');el.textContent=text;el.classList.toggle('error',error);el.classList.add('shown');setTimeout(()=>el.classList.remove('shown'),4500)}
function chip(text,bg,fg){return `<span class="status-badge" style="background:${bg};color:${fg||'#fff'}">${esc(text)}</span>`}
const STATUS_COLOR={active:'#2fa36a',inactive:'#9aa1ab',available:'#2fa36a',enabled:'#2fa36a',disabled:'#b45043',resigned:'#b45043',withdrawn:'#b45043',suspended:'#e0902c',graduated:'#6b7280',enrolled:'#2fa36a',pending:'#6b7280',registration_open:'#2d5a8c',in_progress:'#2fa36a',completed:'#9aa1ab',cancelled:'#b45043'};
const STATUS_LABEL={active:'启用',inactive:'停用',available:'可用',enabled:'开启',disabled:'关闭',resigned:'离职',withdrawn:'退学',suspended:'休学',graduated:'已毕业',enrolled:'在读',pending:'待开课',registration_open:'选课中',in_progress:'进行中',completed:'已结课',cancelled:'已撤销'};
const ROLE_COLOR={admin:'#b45043',teacher:'#2d5a8c',student:'#2fa36a'};
const ROLE_LABEL={admin:'管理员',teacher:'教师',student:'学生'};
function sChip(v){return v?chip(STATUS_LABEL[v]||v,STATUS_COLOR[v]||'#9aa1ab'):esc('—')}
const EFF_LABEL={ongoing:'进行中',not_started:'未开始',ended:'已结束',disabled:'已关闭',enabled:'开启'};
const EFF_COLOR={ongoing:'#2fa36a',not_started:'#e0902c',ended:'#b45043',disabled:'#9aa1ab',enabled:'#2fa36a'};
function effChip(v){return v?chip(EFF_LABEL[v]||v,EFF_COLOR[v]||'#9aa1ab'):esc('—')}
function rChip(v){return v?chip(ROLE_LABEL[v]||v,ROLE_COLOR[v]||'#9aa1ab'):esc('—')}

const EXAM_TYPE_LABEL={final:'期末考试',midterm:'期中考试',makeup:'补考',other:'其他考试'};
const EXAM_TYPE_COLOR={final:'#b45043',midterm:'#2d5a8c',makeup:'#e0902c',other:'#6b7280'};
function eChip(v){return v?chip(EXAM_TYPE_LABEL[v]||v,EXAM_TYPE_COLOR[v]||'#9aa1ab'):esc('—')}

const GENDER_OPTS=[{v:'male',label:'男'},{v:'female',label:'女'}];
const CSTATUS_OPTS=[{v:'active',label:'启用'},{v:'inactive',label:'停用'}];
const CAT_OPTS=[{v:'专业必修',label:'专业必修'},{v:'专业选修',label:'专业选修'},{v:'通识必修',label:'通识必修'},{v:'通识选修',label:'通识选修'}];
const RSTATUS_OPTS=[{v:'available',label:'可用'},{v:'inactive',label:'停用'}];
const EMP_OPTS=[{v:'active',label:'在职'},{v:'resigned',label:'离职'}];
const STU_OPTS=[{v:'enrolled',label:'在读'},{v:'suspended',label:'休学'},{v:'graduated',label:'已毕业'},{v:'withdrawn',label:'退学'}];
const SET_OPTS=[{v:'enabled',label:'开启'},{v:'disabled',label:'关闭'}];
const SEM_OPTS=[{v:'1',label:'第一学期'},{v:'2',label:'第二学期'}];
const CLASS_OPTS=[{v:'pending',label:'待开课'},{v:'registration_open',label:'选课中'},{v:'in_progress',label:'进行中'},{v:'completed',label:'已结课'},{v:'cancelled',label:'已撤销'}];
const WEEKDAY_OPTS=['一','二','三','四','五','六','日'].map((v,i)=>({v:String(i+1),label:`星期${v}`}));
const EXAM_TYPE_OPTS=Object.keys(EXAM_TYPE_LABEL).map(v=>({v,label:EXAM_TYPE_LABEL[v]}));
const PERIOD_TIMES=['08:00-08:45','08:55-09:40','10:00-10:45','10:55-11:40','12:10-12:55','13:05-13:50','14:00-14:45','14:55-15:40','15:50-16:35','16:55-17:40','17:50-18:35','19:20-20:05','20:15-21:00','21:10-21:55'];

const MODULES={
  courses:{title:'课程管理',api:'/admin/courses',idKey:'courseId',search:'keyword',
    columns:[
      {label:'课程',html:r=>`<b>${esc(r.name)}</b><small>${esc(r.courseNo)}</small>`},
      {label:'类别',html:r=>esc(r.courseCategory||'—')},
      {label:'学分',html:r=>esc(r.credits)},
      {label:'学时',html:r=>esc(r.hours)},
      {label:'专业',html:r=>esc(r.majorNames||'—（公共课）')},
      {label:'状态',html:r=>sChip(r.courseStatus)},
      {label:'创建时间',html:r=>esc(r.createdAt)}
    ],
    fields:[
      {name:'courseNo',label:'课程号',type:'text',required:true,show:'create'},
      {name:'name',label:'课程名称',type:'text',required:true},
      {name:'credits',label:'学分',type:'number',step:'0.1',min:'0',required:true},
      {name:'hours',label:'总学时',type:'number',min:'1',required:true},
      {name:'courseCategory',label:'课程类别',type:'select',options:CAT_OPTS,required:true},
      {name:'majorIds',label:'所属专业（可多选）',type:'multiselect',optionsRef:'majors',hint:'不勾选任何专业表示公共课（不归属任何专业）'},
      {name:'courseStatus',label:'状态',type:'select',options:CSTATUS_OPTS,show:'edit'}
    ]},
  classrooms:{title:'教室管理',api:'/admin/classrooms',idKey:'classroomId',search:'building',
    columns:[
      {label:'教室编号',html:r=>esc(r.classroomNo)},
      {label:'教学楼',html:r=>esc(r.building)},
      {label:'容量',html:r=>esc(r.capacity)},
      {label:'状态',html:r=>sChip(r.classroomStatus)},
      {label:'创建时间',html:r=>esc(r.createdAt)}
    ],
    fields:[
      {name:'classroomNo',label:'教室编号',type:'text',required:true,show:'create'},
      {name:'building',label:'教学楼',type:'text',required:true},
      {name:'capacity',label:'容量',type:'number',min:'1',required:true},
      {name:'classroomStatus',label:'状态',type:'select',options:RSTATUS_OPTS,show:'edit'}
    ]},
  teachingClasses:{title:'教学班管理',api:'/admin/teaching-classes',idKey:'teachingClassId',
    columns:[
      {label:'教学班',html:r=>`<b>${esc(r.teachingClassNo)}</b><small>${esc(r.courseNo)}</small>`},
      {label:'课程',html:r=>esc(r.courseName)},
      {label:'类型 / 行政班',html:r=>r.required?`${chip('必修','#e7f0ea','#2f6b4f')}<small>${esc(r.adminMajorName||'')} · ${esc(r.adminEnrollmentYear||'')}级 · ${esc(r.adminClassName||'')}</small>`:'<span class="muted">选修（学生自选）</span>'},
      {label:'学年学期',html:r=>`${esc(r.academicYear)}<small>第 ${esc(r.semester)} 学期</small>`},
      {label:'人数',html:r=>`${esc(r.enrolledCount)} / ${esc(r.capacity)}`},
      {label:'任课教师',html:r=>esc(r.teacherNames||'暂未分配')},
      {label:'状态',html:r=>sChip(r.classStatus)}
    ],
    fields:[
      {name:'courseId',label:'课程',type:'select',optionsRef:'courses',required:true},
      {name:'teachingClassNo',label:'教学班编号',type:'text',required:true,maxlength:'12'},
      {name:'academicYear',label:'学年',type:'text',required:true,placeholder:'如 2026-2027'},
      {name:'semester',label:'学期',type:'select',options:SEM_OPTS,required:true},
      {name:'capacity',label:'教学班容量',type:'number',min:'1',max:'65535'},
      {name:'status',valueKey:'classStatus',label:'状态',type:'select',options:CLASS_OPTS,show:'edit'}
    ]},
  schedules:{title:'排课管理',api:'/admin/schedules',idKey:'classScheduleId',
    columns:[
      {label:'教学班 / 课程',html:r=>`<b>${esc(r.teachingClassNo)}</b><small>${esc(r.courseName)}（${esc(r.courseNo)}）</small>`},
      {label:'学年学期',html:r=>`${esc(r.academicYear)}<small>第 ${esc(r.semester)} 学期</small>`},
      {label:'周次',html:r=>esc(`${r.startWeek}-${r.endWeek} 周`)},
      {label:'上课时间',html:r=>`${esc(WEEKDAY_OPTS[r.weekday-1]?.label||r.weekday)}<small>第 ${esc(r.startPeriod)}-${esc(r.endPeriod)} 节 · ${esc(r.startTime)}-${esc(r.endTime)}</small>`},
      {label:'教室',html:r=>`${esc(r.building)} ${esc(r.classroomNo)}<small>容量 ${esc(r.roomCapacity)}</small>`},
      {label:'任课教师',html:r=>esc(r.teacherNames||'暂未分配')}
    ],
    fields:[
      {name:'teachingClassId',label:'教学班',type:'select',optionsRef:'teachingClasses',required:true},
      {name:'classroomId',label:'教室',type:'select',optionsRef:'classrooms',required:true},
      {name:'weekday',label:'星期',type:'select',options:WEEKDAY_OPTS,required:true,def:'1'},
      {name:'startWeek',label:'开始周次',type:'number',min:'1',max:'255',required:true,def:1},
      {name:'endWeek',label:'结束周次',type:'number',min:'1',max:'255',required:true,def:16},
      {name:'startPeriod',label:'开始节次',type:'number',min:'1',max:'14',required:true,def:1},
      {name:'endPeriod',label:'结束节次',type:'number',min:'1',max:'14',required:true,def:2},
      {name:'startTime',label:'开始时间',type:'time',required:true,def:'08:00'},
      {name:'endTime',label:'结束时间',type:'time',required:true,def:'09:40'}
    ]},
  exams:{title:'考试管理',api:'/admin/exams',idKey:'examId',
    columns:[
      {label:'考试',html:r=>`<b>${esc(r.name)}</b><small>${esc(r.courseNo)} · ${esc(r.examNo)}</small>`},
      {label:'类型',html:r=>eChip(r.examType)},
      {label:'教学班 / 人数',html:r=>`${esc(r.teachingClassNo)}<small>${esc(r.academicYear)} 第 ${esc(r.semester)} 学期 · 已选 ${esc(r.enrolledCount)} 人</small>`},
      {label:'场次时间',html:r=>r.examDate?`${esc(r.examDate)}<small>${esc(r.startTime)}-${esc(r.endTime)}</small>`:'<span class="muted">未设置</span>'},
      {label:'考场',html:r=>r.roomLabel?`${esc(r.roomLabel)}<small>容量 ${esc(r.roomCapacity)}</small>`:'<span class="muted">未安排</span>'},
      {label:'监考 / 考生',html:r=>`监考 ${esc(r.invigilatorCount)} 人<small>考生 ${esc(r.candidateCount)} / ${esc(r.enrolledCount)} 人</small>`}
    ],
    fields:[
      {name:'courseId',label:'课程',type:'select',optionsRef:'courses',required:true,show:'create'},
      {name:'academicYear',label:'学年',type:'text',required:true,show:'create',placeholder:'如 2026-2027'},
      {name:'semester',label:'学期',type:'select',options:SEM_OPTS,required:true,show:'create'},
      {name:'examType',label:'考试类型',type:'select',options:EXAM_TYPE_OPTS,required:true,show:'create'},
      {name:'name',label:'考试名称',type:'text',required:true,maxlength:'100',show:'edit'},
      {name:'examDate',label:'考试日期',type:'date',required:true},
      {name:'startTime',label:'开始时间',type:'time',required:true,def:'09:00'},
      {name:'endTime',label:'结束时间',type:'time',required:true,def:'11:00'}
    ]},
  teachers:{title:'教师档案',api:'/admin/teachers',idKey:'employeeId',search:'keyword',
    columns:[
      {label:'工号',html:r=>esc(r.employeeNo)},
      {label:'姓名',html:r=>`<b>${esc(r.name)}</b><small>${esc(r.gender==='male'?'男':'女')}</small>`},
      {label:'院系',html:r=>esc(r.departmentName||'—')},
      {label:'职称 / 职务',html:r=>`${esc(r.professionalTitle||'—')}<small>${esc(r.jobTitle||'无')}</small>`},
      {label:'在职状态',html:r=>sChip(r.employmentStatus)},
      {label:'账号',html:r=>`${esc(r.username||'未关联')}<small>${r.accountStatus?sChip(r.accountStatus):''}</small>`}
    ],
    fields:[
      {name:'employeeNo',label:'工号',type:'text',required:true,show:'create'},
      {name:'name',label:'姓名',type:'text',required:true},
      {name:'gender',label:'性别',type:'select',options:GENDER_OPTS,required:true},
      {name:'departmentId',label:'所属院系',type:'select',optionsRef:'departments',required:true},
      {name:'professionalTitle',label:'职称',type:'text',placeholder:'如 副教授'},
      {name:'jobTitle',label:'职务',type:'text',placeholder:'如 系主任（可选）'},
      {name:'phone',label:'联系电话',type:'text'},
      {name:'nationalId',label:'身份证号',type:'text',maxlength:'18'},
      {name:'employmentStatus',label:'在职状态',type:'select',options:EMP_OPTS,show:'edit'},
      {name:'accountInfo',label:'关联账号',type:'static',show:'edit'}
    ]},
  students:{title:'学生档案',api:'/admin/students',idKey:'studentId',search:'keyword',
    columns:[
      {label:'学号',html:r=>esc(r.studentNo)},
      {label:'姓名',html:r=>`<b>${esc(r.name)}</b><small>${esc(r.gender==='male'?'男':'女')}</small>`},
      {label:'专业',html:r=>esc(r.majorName||'—')},
      {label:'行政班',html:r=>esc(r.className||'—')},
      {label:'入学年份',html:r=>esc(r.enrollmentYear)},
      {label:'学籍状态',html:r=>sChip(r.studentStatus)},
      {label:'账号',html:r=>`${esc(r.username||'未关联')}<small>${r.accountStatus?sChip(r.accountStatus):''}</small>`}
    ],
    fields:[
      {name:'studentNo',label:'学号',type:'text',required:true,show:'create'},
      {name:'name',label:'姓名',type:'text',required:true},
      {name:'gender',label:'性别',type:'select',options:GENDER_OPTS,required:true},
      {name:'majorId',label:'所属专业',type:'select',optionsRef:'majors',required:true},
      {name:'enrollmentYear',label:'入学年份',type:'number',min:'2000',max:'2100',required:true},
      {name:'className',label:'行政班',type:'text',required:true},
      {name:'phone',label:'联系电话',type:'text'},
      {name:'nationalId',label:'身份证号',type:'text',maxlength:'18'},
      {name:'studentStatus',label:'学籍状态',type:'select',options:STU_OPTS,show:'edit'},
      {name:'accountInfo',label:'关联账号',type:'static',show:'edit'}
    ]},
  users:{title:'用户账号',api:'/admin/users',idKey:'userId',search:'role',
    columns:[
      {label:'用户名',html:r=>esc(r.username)},
      {label:'姓名',html:r=>esc(r.displayName||'—')},
      {label:'角色',html:r=>rChip(r.role)},
      {label:'状态',html:r=>sChip(r.accountStatus)},
      {label:'关联档案',html:r=>esc(r.studentId?`学生 #${r.studentId}`:r.employeeId?`教师 #${r.employeeId}`:'管理员')+(r.studentId?` ${sChip(r.studentStatus)}`:'')+(r.employeeId?` ${sChip(r.employmentStatus)}`:'')},
      {label:'创建时间',html:r=>esc(r.createdAt)}
    ]},
  settings:{title:'选课设置',api:'/admin/selection-settings',idKey:'selectionSettingId',search:null,
    columns:[
      {label:'学年',html:r=>esc(r.academicYear)},
      {label:'学期',html:r=>`第 ${esc(r.semester)} 学期`},
      {label:'状态',html:r=>effChip(r.effectiveStatus||r.status)},
      {label:'开始时间',html:r=>esc(r.startAt||'—')},
      {label:'结束时间',html:r=>esc(r.endAt||'—')}
    ],
    fields:[
      {name:'academicYear',label:'学年',type:'text',required:true,placeholder:'如 2026-2027'},
      {name:'semester',label:'学期',type:'select',options:SEM_OPTS,required:true},
      {name:'startAt',label:'开始时间',type:'datetime-local',required:true,tz:true},
      {name:'endAt',label:'结束时间',type:'datetime-local',required:true,tz:true},
      {name:'status',label:'状态',type:'select',options:SET_OPTS,required:true}
    ]}
};

/* ---------- rendering ---------- */
function renderHead(key){
  const cols=MODULES[key].columns.concat([{label:'操作',html:()=>''}]);
  $(`#${key}-head`).innerHTML='<tr>'+cols.map(c=>`<th>${c.label}</th>`).join('')+'</tr>';
}
function renderRows(key,data){
  const cfg=MODULES[key],body=$(`#${key}-body`);body.innerHTML='';
  const items=data.items||[];
  $(`#${key}-empty`).classList.toggle('hidden',items.length>0);
  for(const r of items){
    const tds=cfg.columns.map(c=>`<td>${c.html(r)}</td>`).join('');
    body.insertAdjacentHTML('beforeend',`<tr>${tds}<td>${actionButtons(key,r)}</td></tr>`);
  }
  bindRowActions(key);
  const info=document.querySelector(`[data-pageinfo="${key}"]`);
  if(info)info.textContent=`第 ${data.page} 页 · 共 ${data.total} 条`;
  const prev=document.querySelector(`[data-prev="${key}"]`),next=document.querySelector(`[data-next="${key}"]`);
  if(prev)prev.disabled=data.page<=1;
  if(next)next.disabled=data.page*data.pageSize>=data.total;
}
function actionButtons(key,r){
  if(key==='users'){
    const dis=r.accountStatus==='disabled';
    const blockedStu=dis&&r.studentStatus&&r.studentStatus!=='enrolled';
    const blockedTea=dis&&r.employmentStatus&&r.employmentStatus!=='active';
    const blocked=blockedStu||blockedTea;
    const title=blockedStu?`学籍状态为${STATUS_LABEL[r.studentStatus]||r.studentStatus}，不能启用`:blockedTea?`在职状态为${STATUS_LABEL[r.employmentStatus]||r.employmentStatus}，不能启用`:'';
    return `<div class="roster-actions"><button class="mini${dis?'':' danger'}" data-toggle="${r.userId}" data-status="${dis?'active':'disabled'}" ${blocked?`disabled title="${esc(title)}"`:`title="${dis?'启用账号':'停用账号'}"`}>${dis?'启用':'停用'}</button><button class="mini" data-pwd="${r.userId}">重置密码</button></div>`;
  }
  const edit=`<button class="mini" data-edit="${r[MODULES[key].idKey]}">编辑</button>`;
  if(key==='teachingClasses'){
    const assign=`<button class="mini" data-assign="${r.teachingClassId}">任课教师</button>`;
    const del=r.classStatus==='cancelled'?'':`<button class="mini danger" data-del="${r.teachingClassId}">撤销</button>`;
    return `<div class="roster-actions">${edit}${assign}${del}</div>`;
  }
  if(key==='schedules')return `<div class="roster-actions">${edit}<button class="mini danger" data-del="${r.classScheduleId}">删除</button></div>`;
  if(key==='exams')return `<div class="roster-actions">${edit}<button class="mini" data-arrange="${r.examId}">安排</button><button class="mini danger" data-del="${r.examId}">删除</button></div>`;
  return `<div class="roster-actions">${edit}</div>`;
}
function bindRowActions(key){
  const body=$(`#${key}-body`);
  body.querySelectorAll('[data-edit]').forEach(b=>b.onclick=()=>openForm(key,'edit',rowByKey(key,b.dataset.edit)));
  body.querySelectorAll('[data-del]').forEach(b=>b.onclick=()=>doDelete(key,b.dataset.del));
  body.querySelectorAll('[data-toggle]').forEach(b=>b.onclick=()=>toggleUser(b.dataset.toggle,b.dataset.status));
  body.querySelectorAll('[data-pwd]').forEach(b=>b.onclick=()=>openPwdForm(b.dataset.pwd));
  body.querySelectorAll('[data-assign]').forEach(b=>b.onclick=()=>openAssignments(rowByKey(key,b.dataset.assign)));
  body.querySelectorAll('[data-arrange]').forEach(b=>b.onclick=()=>openArrange(b.dataset.arrange));
}
function rowByKey(key,id){const body=$(`#${key}-body`);/* store rows on data attr is overkill; re-fetch is not needed because edit form only needs current values which render already used. */
  // We keep a cache of the last loaded rows per module.
  return (MODULES[key]._rows||[]).find(r=>String(r[MODULES[key].idKey])===String(id));}

async function loadModule(key,page){
  pages[key]=page||pages[key]||1;
  const cfg=MODULES[key];
  const q=new URLSearchParams({page:String(pages[key]),pageSize:'20'});
  document.querySelectorAll(`[data-filter="${key}"] [name]`).forEach(f=>{if(String(f.value).trim())q.set(f.name,String(f.value).trim())});
  const body=$(`#${key}-body`);
  if(body)body.innerHTML='<tr><td colspan="99" class="empty">加载中…</td></tr>';
  $(`#${key}-empty`)?.classList.add('hidden');
  try{const d=await request(`${cfg.api}?${q}`);cfg._rows=d.items||[];renderRows(key,d)}catch(e){
    if(body)body.innerHTML='';
    $(`#${key}-empty`).textContent='数据加载失败';
    $(`#${key}-empty`).classList.remove('hidden');
    notify(e.message,true);
  }
}

/* ---------- modal form ---------- */
function resolveOptions(field){
  if(field.options)return field.options;
  if(field.optionsRef==='majors')return refs.majors.map(m=>({v:m.majorId,label:`${m.majorName}（${m.majorNo}）`}));
  if(field.optionsRef==='departments')return refs.departments.map(d=>({v:d.departmentId,label:`${d.departmentName}（${d.departmentNo}）`}));
  if(field.optionsRef==='courses')return refs.courses.map(c=>({v:c.courseId,label:`${c.name}（${c.courseNo}）${c.courseStatus==='active'?'':' · 已停用'}`}));
  if(field.optionsRef==='classrooms')return refs.classrooms.map(r=>({v:r.classroomId,label:`${r.building} ${r.classroomNo} · 容量 ${r.capacity}${r.classroomStatus==='available'?'':' · 已停用'}`}));
  if(field.optionsRef==='teachingClasses')return refs.teachingClasses.filter(c=>['pending','registration_open','in_progress'].includes(c.classStatus)).map(c=>({v:c.teachingClassId,label:`${c.teachingClassNo} · ${c.courseName} · ${c.academicYear} 第${c.semester}学期 · ${c.capacity}人`}));
  return [];
}
function openTeachingClassCreate(){
  formCtx={key:'teachingClasses',mode:'create'};
  $('#form-title').textContent='新建教学班';
  $('#form-message').textContent='';
  $('#form-submit').textContent='保存';$('#form-submit').disabled=false;$('#form-submit').style.display='';
  const courseOpts=refs.courses.map(c=>`<option value="${c.courseId}">${esc(c.name)}（${esc(c.courseNo)}）${c.courseStatus==='active'?'':' · 已停用'}</option>`).join('');
  const teacherChecks=refs.teachers.filter(t=>t.employmentStatus==='active'&&t.accountStatus==='active').map(t=>`<label style="display:flex;align-items:center;gap:6px;font-weight:400;text-align:left"><input type="checkbox" name="tcTeacher" value="${t.employeeId}" style="width:16px;height:16px;flex:0 0 auto"><span>${esc(t.name)}（${esc(t.employeeNo)}）</span></label>`).join('')||'<span class="muted">暂无可用教师（请先准备教师档案与启用账号）</span>';
  $('#form-fields').innerHTML=`
    <label>课程<select name="courseId" required>${courseOpts||'<option value="">暂无课程</option>'}</select></label>
    <label>教学班编号<input name="teachingClassNo" type="text" required maxlength="12"></label>
    <label>学年<input name="academicYear" type="text" required placeholder="如 2026-2027"></label>
    <label>学期<select name="semester">${SEM_OPTS.map(o=>`<option value="${o.v}">${esc(o.label)}</option>`).join('')}</select></label>
    <label data-wide id="tc-admin-wrap" class="hidden">行政班<select name="adminClassKey"></select><small class="muted" id="tc-admin-hint"></small></label>
    <label data-wide id="tc-capacity-wrap">教学班容量<input name="capacity" type="number" min="1" max="65535" value="40"></label>
    <label data-wide>任课教师（可多选，建班后自动分配）<div id="tc-teacher-box" style="display:grid;grid-template-columns:repeat(2,1fr);gap:6px 14px;max-height:170px;overflow:auto;padding:8px;border:1px solid #d5dde8;border-radius:8px">${teacherChecks}</div></label>
    <div data-wide class="notice" id="tc-hint" style="border:1px dashed #c8d2e0;border-radius:8px;padding:10px 12px;font-size:13px;color:#374151"></div>`;
  const courseSel=$('#form-fields [name="courseId"]');
  const update=()=>{
    const course=refs.courses.find(c=>String(c.courseId)===String(courseSel.value));
    const required=!!course&&['专业必修','通识必修'].includes(course.courseCategory);
    const admWrap=$('#tc-admin-wrap'),capWrap=$('#tc-capacity-wrap'),hint=$('#tc-hint');
    if(required){
      admWrap.classList.remove('hidden');capWrap.classList.add('hidden');
      const majorIds=new Set((course.majors||[]).map(m=>String(m.majorId)));
      const list=(refs.adminClasses||[]).filter(a=>majorIds.size===0||majorIds.has(String(a.majorId)));
      const sel=$('#form-fields [name="adminClassKey"]');
      sel.innerHTML=list.length?list.map(a=>`<option value="${a.majorId}|${a.enrollmentYear}|${esc(a.className)}">${esc(a.majorName)} · ${esc(a.enrollmentYear)}级 · ${esc(a.className)}（${esc(a.studentCount)}人）</option>`).join(''):'<option value="">无可选行政班</option>';
      $('#tc-admin-hint').textContent='必修课：名单=所选行政班全部在读学生，容量自动等于行政班人数';
      hint.innerHTML=(course.majors&&course.majors.length)?`专业范围：${course.majors.map(m=>esc(m.majorName)).join('、')}`:'通识必修：覆盖全校所有行政班';
    }else{
      admWrap.classList.add('hidden');capWrap.classList.remove('hidden');
      hint.innerHTML='选修课：学生自主选课，此处仅需设置教学班容量';
    }
  };
  courseSel.onchange=update;
  update();
  $('#form-modal').classList.remove('hidden');
  setTimeout(()=>$('#form-fields [name="teachingClassNo"]')?.focus(),50);
}
async function openForm(key,mode,row){
  const cfg=MODULES[key];if(!cfg.fields)return;
  if(key==='teachingClasses'&&mode==='create'){return openTeachingClassCreate();}
  formCtx={key,mode,id:row?row[cfg.idKey]:null,row};
  $('#form-submit').textContent='保存';$('#form-submit').disabled=false;$('#form-submit').style.display='';
  $('#form-title').textContent=(mode==='edit'?'编辑':'新建')+cfg.title;
  $('#form-message').textContent='';
  const fields=cfg.fields.filter(f=>!f.show||f.show===mode);
  $('#form-fields').innerHTML=fields.map(f=>{
    if(f.type==='static'){
      const text=row&&row.username?`${row.username}${row.accountStatus?'（'+(row.accountStatus==='active'?'启用':'停用')+'）':''}`:'未关联（请在账号管理新建账号）';
      return `<label>${esc(f.label)}<input type="text" value="${esc(text)}" disabled></label>`;
    }
    if(f.type==='multiselect'){
      const opts=resolveOptions(f);
      const cur=row?row[f.valueKey||f.name]:null;
      const sel=new Set(Array.isArray(cur)?cur.map(String):[]);
      const items=opts.map(o=>`<label class="ms-item"><input type="checkbox" name="${f.name}" value="${esc(o.v)}" ${sel.has(String(o.v))?'checked':''}><span>${esc(o.label)}</span></label>`).join('');
      return `<div class="form-multiselect"><div class="ms-title">${esc(f.label)}</div><div class="ms-list">${items||'<span class="muted">暂无可选专业</span>'}</div>${f.hint?`<small class="muted">${esc(f.hint)}</small>`:''}</div>`;
    }
    let v=row?row[f.valueKey||f.name]??'':(f.def??'');
    let input;
    if(f.type==='select'){
      const opts=resolveOptions(f);
      const empty=f.allowEmpty?`<option value="">${esc(f.emptyLabel||'— 不设置 —')}</option>`:'';
      const optsHtml=opts.map(o=>`<option value="${esc(o.v)}" ${String(o.v)===String(v)?'selected':''}>${esc(o.label)}</option>`).join('');
      input=`<select name="${f.name}" ${f.required?'required':''}>${empty}${optsHtml}</select>`;
    }else{
      const val=f.type==='datetime-local'?String(v).slice(0,16):v;
      input=`<input name="${f.name}" type="${f.type}" value="${esc(val)}" ${f.required?'required':''}${f.min?` min="${f.min}"`:''}${f.max?` max="${f.max}"`:''}${f.step?` step="${f.step}"`:''}${f.maxlength?` maxlength="${f.maxlength}"`:''}${f.minlength?` minlength="${f.minlength}"`:''}${f.placeholder?` placeholder="${esc(f.placeholder)}"`:''}>`;
    }
    return `<label>${esc(f.label)}${input}</label>`;
  }).join('');
  if(key==='schedules'){
    const fields=$('#form-fields');
    const syncTimes=()=>{
      const first=PERIOD_TIMES[Number(fields.querySelector('[name="startPeriod"]').value)-1];
      const last=PERIOD_TIMES[Number(fields.querySelector('[name="endPeriod"]').value)-1];
      if(first)fields.querySelector('[name="startTime"]').value=first.split('-')[0];
      if(last)fields.querySelector('[name="endTime"]').value=last.split('-')[1];
    };
    fields.querySelector('[name="startPeriod"]').onchange=syncTimes;
    fields.querySelector('[name="endPeriod"]').onchange=syncTimes;
  }
  if(key==='exams'&&mode==='create'){
    const box=document.createElement('div');
    box.id='exam-class-preview';
    box.style.cssText='grid-column:1/-1;margin-top:6px;padding:10px 12px;border:1px dashed #c8d2e0;border-radius:8px;font-size:13px;line-height:1.7;color:#374151';
    $('#form-fields').appendChild(box);
    const update=()=>{
      const pick=n=>$(`#form-fields [name="${n}"]`)?.value.trim()||'';
      const courseId=pick('courseId'),year=pick('academicYear'),sem=pick('semester');
      if(!courseId||!year||!sem){
        box.innerHTML='选择课程、学年与学期后，将自动为该课程该学期的<b>全部教学班</b>创建考试（同一时间）。';
        return;
      }
      const classes=refs.teachingClasses.filter(c=>String(c.courseId)===String(courseId)&&c.academicYear===year&&String(c.semester)===String(sem)&&c.classStatus!=='cancelled');
      if(!classes.length){box.innerHTML='<b style="color:#b45043">该课程该学期没有可安排考试的教学班，无法创建。</b>';return}
      const empty=classes.filter(c=>Number(c.enrolledCount)===0).length;
      box.innerHTML=`<b>将自动纳入 ${classes.length} 个教学班（同一考试时间）：</b>`+
        classes.map(c=>`<div>${esc(c.teachingClassNo)} · 已选 ${esc(c.enrolledCount)} / ${esc(c.capacity)} 人${Number(c.enrolledCount)===0?' <b style="color:#b45043">无学生</b>':''}</div>`).join('')+
        (empty?`<div style="color:#b45043;margin-top:4px">存在 ${empty} 个无学生教学班，提交将被拒绝。</div>`:'');
    };
    ['courseId','academicYear','semester'].forEach(n=>{
      const el=$(`#form-fields [name="${n}"]`);
      if(el){el.addEventListener('change',update);el.addEventListener('input',update)}
    });
    update();
  }
  $('#form-modal').classList.remove('hidden');
  setTimeout(()=>$('#form-fields input:not([disabled]), #form-fields select')?.[0]?.focus(),50);
}
async function openUserForm(){
  formCtx={key:'users',mode:'createUser'};
  $('#form-title').textContent='新建账号';
  $('#form-message').textContent='';
  $('#form-fields').innerHTML=`
    <label>登录账号<input name="username" type="text" required maxlength="30"></label>
    <label>初始密码<input name="password" type="text" required minlength="6" placeholder="至少 6 位"></label>
    <label>角色<select name="role"><option value="student">学生</option><option value="teacher">教师</option><option value="admin">管理员</option></select></label>
    <label data-wide id="profile-label">关联档案<select name="profileId"></select></label>`;
  $('#form-fields [name="role"]').onchange=e=>fillProfileOptions(e.target.value);
  await fillProfileOptions('student');
  $('#form-modal').classList.remove('hidden');
}
async function fillProfileOptions(role){
  const label=$('#profile-label'),sel=$('#form-fields [name="profileId"]');
  if(role==='admin'){label.classList.add('hidden');sel.required=false;sel.innerHTML='';return;}
  label.classList.remove('hidden');sel.required=true;
  label.firstChild.textContent=role==='student'?'关联学生档案':'关联教师档案';
  try{
    const url=role==='student'?'/admin/students?unlinked=true&page=1&pageSize=100':'/admin/teachers?unlinked=true&page=1&pageSize=100';
    const d=await request(url);const items=d.items||[];
    sel.innerHTML=items.length
      ?items.map(x=>`<option value="${role==='student'?x.studentId:x.employeeId}">${esc(role==='student'?`${x.name}（${x.studentNo}）`:`${x.name}（${x.employeeNo}）`)}</option>`).join('')
      :'<option value="">（暂无可关联档案，请先在档案页新建）</option>';
  }catch(e){notify(e.message,true)}
}
async function openAssignments(row){
  if(!row)return;
  try{
    const d=await request(`/admin/teaching-classes/${row.teachingClassId}/teachers?page=1&pageSize=100`);
    const assigned=d.items||[],assignedIds=new Set(assigned.map(x=>String(x.employeeId)));
    const candidates=refs.teachers.filter(t=>t.employmentStatus==='active'&&t.accountStatus==='active'&&!assignedIds.has(String(t.employeeId)));
    formCtx={key:'teachingClasses',mode:'assignments',id:row.teachingClassId,row};
    $('#form-title').textContent=`任课教师 · ${row.teachingClassNo}`;
    $('#form-message').textContent='';
    $('#form-submit').textContent='分配教师';$('#form-submit').disabled=candidates.length===0;
    const current=assigned.length?assigned.map(t=>`<div class="assignment-row"><div><b>${esc(t.name)}</b><small>${esc(t.employeeNo)} · ${esc(t.departmentName)}</small></div><button type="button" class="mini danger" data-unassign="${t.employeeId}">移除</button></div>`).join(''):'<div class="empty">暂未分配任课教师</div>';
    const options=candidates.length?candidates.map(t=>`<option value="${t.employeeId}">${esc(t.name)}（${esc(t.employeeNo)}） · ${esc(t.departmentName)}</option>`).join(''):'<option value="">暂无可分配教师</option>';
    $('#form-fields').innerHTML=`<div id="assignment-list">${current}</div><label data-wide>添加任课教师<select name="employeeId" ${candidates.length?'':'disabled'}>${options}</select></label>`;
    document.querySelectorAll('#form-fields [data-unassign]').forEach(b=>b.onclick=()=>unassignTeacher(row,b.dataset.unassign));
    $('#form-modal').classList.remove('hidden');
  }catch(e){notify(e.message,true)}
}
async function unassignTeacher(row,employeeId){
  if(!confirm('确认移除该任课教师？'))return;
  try{
    await request(`/admin/teaching-classes/${row.teachingClassId}/teachers/${employeeId}`,{method:'DELETE'});
    notify('任课关系已移除');loadModule('teachingClasses',pages.teachingClasses);await openAssignments(row);
  }catch(e){notify(e.message,true)}
}
/* ---------- exam arrangement modal ---------- */
async function openArrange(examId){
  const row=(MODULES.exams._rows||[]).find(r=>String(r.examId)===String(examId));
  if(!row)return;
  formCtx={key:'exams',mode:'arrange',id:row.examId,row};
  $('#form-title').textContent=`考试安排 · ${row.name}`;
  $('#form-message').textContent='';
  $('#form-submit').style.display='none';
  $('#form-fields').innerHTML='<div style="grid-column:1/-1" class="empty">加载中…</div>';
  $('#form-modal').classList.remove('hidden');
  try{await renderArrange(examId)}catch(e){notify(e.message,true)}
}
function examRow(examId){return (MODULES.exams._rows||[]).find(r=>String(r.examId)===String(examId))}
async function reloadArrange(examId){
  await loadModule('exams',pages.exams);
  const row=examRow(examId);
  if(!row){closeForm();return}
  if(formCtx)formCtx.row=row;
  $('#form-title').textContent=`考试安排 · ${row.name}`;
  await renderArrange(examId);
}
async function renderArrange(examId){
  const row=examRow(examId);
  if(!row)return;
  const [enrolls,cands]=await Promise.all([
    request(`/admin/exams/${examId}/enrollments`),
    request(`/admin/exams/${examId}/candidates?page=1&pageSize=100`)
  ]);
  let invig=[];
  if(row.examScheduleId){
    const d=await request(`/admin/exam-schedules/${row.examScheduleId}/invigilators?page=1&pageSize=100`);
    invig=d.items||[];
  }
  let extraSchedules=[];
  if(Number(row.scheduleCount)>1){
    const sl=await request(`/admin/exam-schedules?page=1&pageSize=100&courseId=${row.courseId}`);
    extraSchedules=(sl.items||[]).filter(s=>String(s.examId)===String(examId))
      .sort((a,b)=>a.examScheduleId-b.examScheduleId).slice(1);
  }
  const timeText=row.examDate?`${row.examDate} ${row.startTime}-${row.endTime}`:'尚未设置场次时间';
  const roomOptions='<option value="">— 请选择考场 —</option>'+refs.classrooms.map(r=>`<option value="${r.classroomId}" ${String(r.classroomId)===String(row.classroomId)?'selected':''}>${esc(`${r.building} ${r.classroomNo} · 容量 ${r.capacity}${r.classroomStatus==='available'?'':' · 已停用'}`)}</option>`).join('');
  const assignedIds=new Set(invig.map(i=>String(i.employeeId)));
  const teacherOpts=refs.teachers.filter(t=>t.employmentStatus==='active'&&t.accountStatus==='active'&&!assignedIds.has(String(t.employeeId)))
    .map(t=>`<option value="${t.employeeId}">${esc(`${t.name}（${t.employeeNo}） · ${t.departmentName}`)}</option>`).join('');
  const invigRows=invig.length?invig.map(t=>`<div class="assignment-row"><div><b>${esc(t.name)}</b><small>${esc(t.employeeNo)} · ${esc(t.departmentName)}</small></div><button type="button" class="mini danger" data-remove-invigilator="${t.employeeId}">移除</button></div>`).join(''):'<div class="empty">暂未分配监考教师</div>';
  const candidateList=cands.items||[];
  const candidateRows=candidateList.length?candidateList.map(c=>`<div class="assignment-row"><div><b>${esc(c.studentName)}</b><small>${esc(c.studentNo)} · 座位 ${esc(c.seatNo||'—')}</small></div><button type="button" class="mini danger" data-remove-candidate="${c.enrollmentId}">移除</button></div>`).join(''):'<div class="empty">暂未分配考生</div>';
  const remaining=(enrolls||[]).filter(e=>!e.assigned).length;
  $('#form-fields').innerHTML=`
    <div style="grid-column:1/-1;padding:10px 12px;border:1px solid #e4e8ee;border-radius:8px"><b>场次时间</b><div style="color:#6b7280;margin-top:4px">${esc(timeText)}　·　${esc(row.teachingClassNo)} · 已选 ${esc(row.enrolledCount)} 人</div></div>
    <div style="grid-column:1/-1"><label>考场<select id="arrange-room">${roomOptions}</select></label><button type="button" class="mini" id="arrange-save-room">${row.examScheduleId?'更换考场':'安排考场'}</button></div>
    ${extraSchedules.length?`<div style="grid-column:1/-1;padding:10px 12px;border:1px solid #e6c3be;background:#fbf3f2;border-radius:8px;color:#8a3c33">该考试存在 ${extraSchedules.length+1} 条历史考场安排（每场考试应只有 1 个考场）。<div style="margin-top:6px"><button type="button" class="mini" id="arrange-clean-schedules">保留首个考场并清理其余</button></div></div>`:''}
    <div style="grid-column:1/-1"><div style="margin-bottom:6px"><b>监考教师</b></div>${invigRows}</div>
    ${row.examScheduleId?`<div style="grid-column:1/-1"><label>添加监考教师<select id="arrange-invigilator">${teacherOpts||'<option value="">暂无可分配教师</option>'}</select></label><button type="button" class="mini" id="arrange-add-invigilator" ${teacherOpts?'':'disabled'}>添加监考</button></div>`:'<div style="grid-column:1/-1" class="empty">安排考场后可分配监考</div>'}
    <div style="grid-column:1/-1"><div style="margin-bottom:6px"><b>考生座位</b>（座位随机生成）</div>${candidateRows}<div style="margin-top:8px"><button type="button" class="mini" id="arrange-assign-all" ${(!row.examScheduleId||remaining===0||extraSchedules.length)?'disabled':''}>一键分配剩余 ${remaining} 人</button></div></div>`;

  $('#arrange-save-room').onclick=async()=>{
    const roomId=$('#arrange-room').value;
    if(!roomId){notify('请选择考场',true);return}
    try{
      if(row.examScheduleId)await request(`/admin/exam-schedules/${row.examScheduleId}`,{method:'PUT',body:JSON.stringify({classroomId:Number(roomId)})});
      else await request('/admin/exam-schedules',{method:'POST',body:JSON.stringify({examId:Number(examId),classroomId:Number(roomId)})});
      notify(row.examScheduleId?'考场已更换':'考场已安排');
      await reloadArrange(examId);
    }catch(e){notify(e.message,true)}
  };
  if($('#arrange-clean-schedules')){
    $('#arrange-clean-schedules').onclick=async()=>{
      if(!confirm(`确认删除 ${extraSchedules.length} 条多余考场安排？相关监考与考生座位将一并清除。`))return;
      try{
        for(const s of extraSchedules){
          await request(`/admin/exam-schedules/${s.examScheduleId}`,{method:'DELETE'});
        }
        notify('多余考场安排已清理');await reloadArrange(examId);
      }catch(e){notify(e.message,true)}
    };
  }
  if($('#arrange-add-invigilator')){
    $('#arrange-add-invigilator').onclick=async()=>{
      const employeeId=$('#arrange-invigilator').value;
      if(!employeeId){notify('请选择监考教师',true);return}
      try{
        await request(`/admin/exam-schedules/${row.examScheduleId}/invigilators`,{method:'POST',body:JSON.stringify({employeeId:Number(employeeId)})});
        notify('监考教师已分配');await reloadArrange(examId);
      }catch(e){notify(e.message,true)}
    };
  }
  document.querySelectorAll('#form-fields [data-remove-invigilator]').forEach(b=>{
    b.onclick=async()=>{
      if(!confirm('确认取消该教师的监考安排？'))return;
      try{
        await request(`/admin/exam-schedules/${row.examScheduleId}/invigilators/${b.dataset.removeInvigilator}`,{method:'DELETE'});
        notify('监考安排已取消');await reloadArrange(examId);
      }catch(e){notify(e.message,true)}
    };
  });
  $('#arrange-assign-all').onclick=async()=>{
    try{
      const res=await request(`/admin/exams/${examId}/candidates`,{method:'POST'});
      notify(res.createdCount?`已随机分配 ${res.createdCount} 名考生`:'全部考生均已分配');
      await reloadArrange(examId);
    }catch(e){notify(e.message,true)}
  };
  document.querySelectorAll('#form-fields [data-remove-candidate]').forEach(b=>{
    b.onclick=async()=>{
      if(!confirm('确认移除该考生的座位分配？'))return;
      try{
        await request(`/admin/exams/${examId}/candidates/${b.dataset.removeCandidate}`,{method:'DELETE'});
        notify('考生分配已移除');await reloadArrange(examId);
      }catch(e){notify(e.message,true)}
    };
  });
}
function openPwdForm(userId){
  formCtx={key:'users',mode:'pwd',id:userId};
  $('#form-title').textContent='重置用户密码';
  $('#form-message').textContent='';
  $('#form-fields').innerHTML=`<label>新密码<input name="newPassword" type="text" required minlength="6" placeholder="至少 6 位"></label>`;
  $('#form-modal').classList.remove('hidden');
}
function closeForm(){$('#form-modal').classList.add('hidden');formCtx=null;$('#form-submit').disabled=false;$('#form-submit').textContent='保存';$('#form-submit').style.display=''}
function collectFields(mode){
  const cfg=MODULES[formCtx.key];const payload={};
  $('#form-fields').querySelectorAll('[name]').forEach(el=>{
    const name=el.name,raw=el.value;
    if(el.disabled){return} // 只读展示字段不入参
    const f=cfg.fields?cfg.fields.find(x=>x.name===name):null;
    if(f&&f.type==='multiselect'){
      payload[name]=[...$('#form-fields').querySelectorAll(`[name="${name}"]`)].filter(x=>x.checked).map(x=>Number(x.value));
      return;
    }
    if(raw===''||raw==null){return}
    const type=f?f.type:(name==='newPassword'?'text':'text');
    if(type==='number')payload[name]=Number(raw);
    else if(f&&f.tz)payload[name]=raw+':00+08:00'; // datetime-local -> append seconds + tz
    else payload[name]=raw;
  });
  return payload;
}
async function submitForm(){
  if(!formCtx)return;
  const {key,mode,id}=formCtx;const msg=$('#form-message');msg.textContent='';
  try{
    if(mode==='createUser'){
      const f=$('#form-fields');
      const role=f.querySelector('[name="role"]').value;
      const payload={username:f.querySelector('[name="username"]').value.trim(),password:f.querySelector('[name="password"]').value,role};
      if(role!=='admin'){
        const pid=f.querySelector('[name="profileId"]').value;
        if(!pid)throw Error('请选择要关联的档案');
        payload[role==='student'?'studentId':'employeeId']=Number(pid);
      }
      await request('/admin/users',{method:'POST',body:JSON.stringify(payload)});
      notify('账号已创建');closeForm();loadModule('users',pages.users);return;
    }
    if(mode==='assignments'){
      const row=formCtx.row,employeeId=$('#form-fields [name="employeeId"]').value;
      if(!employeeId)throw Error('请选择要分配的教师');
      await request(`/admin/teaching-classes/${id}/teachers`,{method:'POST',body:JSON.stringify({employeeId:Number(employeeId)})});
      notify('任课教师已分配');loadModule('teachingClasses',pages.teachingClasses);await openAssignments(row);return;
    }
    if(mode==='create'&&key==='teachingClasses'){
      const f=$('#form-fields');
      const courseId=f.querySelector('[name="courseId"]').value;
      if(!courseId)throw Error('请选择课程');
      const teachingClassNo=f.querySelector('[name="teachingClassNo"]').value.trim();
      const academicYear=f.querySelector('[name="academicYear"]').value.trim();
      const semester=Number(f.querySelector('[name="semester"]').value);
      const course=refs.courses.find(c=>String(c.courseId)===String(courseId));
      const required=!!course&&['专业必修','通识必修'].includes(course.courseCategory);
      const payload={courseId:Number(courseId),teachingClassNo,academicYear,semester};
      if(required){
        const ak=f.querySelector('[name="adminClassKey"]').value;
        if(!ak)throw Error('请选择行政班');
        const parts=ak.split('|');
        payload.adminMajorId=Number(parts[0]);
        payload.adminEnrollmentYear=Number(parts[1]);
        payload.adminClassName=parts.slice(2).join('|');
      }else{
        const cap=f.querySelector('[name="capacity"]').value;
        if(!cap||Number(cap)<1)throw Error('请填写教学班容量');
        payload.capacity=Number(cap);
      }
      const teacherIds=[...f.querySelectorAll('[name="tcTeacher"]:checked')].map(x=>Number(x.value));
      if(teacherIds.length)payload.teacherIds=teacherIds;
      const res=await request(MODULES.teachingClasses.api,{method:'POST',body:JSON.stringify(payload)});
      notify(required?`教学班已创建，自动入班 ${res.enrolledCount||0} 人`:'教学班已创建');
      closeForm();await loadReferenceData();loadModule('teachingClasses',pages.teachingClasses);return;
    }
    const payload=collectFields(mode);
    if(key==='exams'&&mode==='create'){
      const res=await request(MODULES.exams.api,{method:'POST',body:JSON.stringify(payload)});
      notify(`已为 ${res.exams?.length||0} 个教学班创建考试`);
      closeForm();loadModule('exams',pages.exams);return;
    }
    if(mode==='pwd'){await request(`/admin/users/${id}/password`,{method:'PUT',body:JSON.stringify(payload)});notify('密码已重置');}
    else if(mode==='edit'){await request(`${MODULES[key].api}/${id}`,{method:'PUT',body:JSON.stringify(payload)});notify('修改成功');}
    else{await request(MODULES[key].api,{method:'POST',body:JSON.stringify(payload)});notify('创建成功');}
    closeForm();if(['courses','classrooms','teachers','teachingClasses'].includes(key))await loadReferenceData();loadModule(key,pages[key]);
  }catch(e){msg.textContent=e.message}
}
async function doDelete(key,id){
  const label={teachingClasses:'撤销该教学班',schedules:'删除该排课记录',exams:'删除该考试（同时清除该教学班的考场、监考与考生座位）'}[key]||'删除该记录';
  if(!confirm(`确认${label}？`))return;
  try{await request(`${MODULES[key].api}/${id}`,{method:'DELETE'});notify('操作成功');if(['teachingClasses'].includes(key))await loadReferenceData();loadModule(key,pages[key])}catch(e){notify(e.message,true)}
}
async function toggleUser(userId,status){
  if(!confirm(status==='disabled'?'确认停用该账号？停用后将无法登录。':'确认启用该账号？'))return;
  try{await request(`/admin/users/${userId}/status`,{method:'PUT',body:JSON.stringify({status})});notify('操作成功');loadModule('users',pages.users)}catch(e){notify(e.message,true)}
}

async function loadReferenceData(){
  const [majors,departments,courses,teachers,classrooms,teachingClasses,adminClasses]=await Promise.all([
    request('/admin/majors'),request('/admin/departments'),
    request('/admin/courses?page=1&pageSize=100'),request('/admin/teachers?page=1&pageSize=100'),
    request('/admin/classrooms?page=1&pageSize=100'),request('/admin/teaching-classes?page=1&pageSize=100'),
    request('/admin/administrative-classes')
  ]);
  refs.majors=majors;refs.departments=departments;refs.courses=courses.items||[];refs.teachers=teachers.items||[];
  refs.classrooms=classrooms.items||[];refs.teachingClasses=teachingClasses.items||[];refs.adminClasses=adminClasses||[];
  document.querySelectorAll('select[data-course-filter]').forEach(filter=>{
    const selected=filter.value;
    filter.innerHTML='<option value="">全部课程</option>'+refs.courses.map(c=>`<option value="${c.courseId}">${esc(c.name)}（${esc(c.courseNo)}）</option>`).join('');
    filter.value=selected;
  });
}

/* ---------- init ---------- */
function switchModule(key){
  current=key;
  document.querySelectorAll('.side-link[data-module]').forEach(b=>b.classList.toggle('active',b.dataset.module===key));
  Object.keys(MODULES).forEach(k=>$(`#${k}-panel`).classList.toggle('hidden',k!==key));
  loadModule(key,pages[key]);
}
async function logout(callApi=true){if(callApi&&token)try{await request('/auth/logout',{method:'POST'})}catch{}token=null;sessionStorage.removeItem(tokenKey);location.href='/'}
async function init(){
  if(!token){location.href='/';return}
  try{
    const p=await request('/auth/profile');
    if(p.role!=='admin'){notify('该账号不是管理员，已跳转');location.href='/';return}
    $('#user').textContent=p.username;$('#role-chip').classList.remove('hidden');$('#role-name').textContent='管理员';$('#logout').classList.remove('hidden');$('#app-view').classList.remove('hidden');
    await loadReferenceData();
    Object.keys(MODULES).forEach(renderHead);
    document.querySelectorAll('.side-link[data-module]').forEach(b=>b.onclick=()=>switchModule(b.dataset.module));
    document.querySelectorAll('[data-add]').forEach(b=>b.onclick=()=>{const k=b.dataset.add;k==='users'?openUserForm():openForm(k,'create')});
    document.querySelectorAll('[data-filter]').forEach(f=>f.onsubmit=e=>{e.preventDefault();const k=f.dataset.filter;pages[k]=1;loadModule(k,1)});
    document.querySelectorAll('[data-prev]').forEach(b=>b.onclick=()=>{const k=b.dataset.prev;if(pages[k]>1){pages[k]--;loadModule(k)}});
    document.querySelectorAll('[data-next]').forEach(b=>b.onclick=()=>{const k=b.dataset.next;pages[k]++;loadModule(k)});
    $('#form-cancel').onclick=closeForm;$('#form-card').onsubmit=e=>{e.preventDefault();submitForm()};
    $('#logout').onclick=()=>logout();$('#side-logout').onclick=()=>logout();
    $('#form-modal').onclick=e=>{if(e.target.id==='form-modal')closeForm()};
    switchModule('courses');
  }catch(e){notify(e.message,true)}
}
init();
