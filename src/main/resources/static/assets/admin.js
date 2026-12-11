/* 管理员基础资料控制台 */
const $=s=>document.querySelector(s);const tokenKey='edusystem.token';let token=sessionStorage.getItem(tokenKey);
const refs={majors:[],departments:[]};
const pages={courses:1,classrooms:1,teachers:1,students:1,users:1,settings:1};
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
const TYPE_LABEL={theory:'理论课',lab:'实验课',pe:'体育课',politics:'思政课',elective:'选修/实践'};
const TYPE_COLOR={theory:'#4a86d8',lab:'#3aa367',pe:'#e0902c',politics:'#8b6ad4',elective:'#35a0b5'};
const STATUS_COLOR={active:'#2fa36a',inactive:'#9aa1ab',available:'#2fa36a',enabled:'#2fa36a',disabled:'#b45043',resigned:'#b45043',withdrawn:'#b45043',suspended:'#e0902c',graduated:'#6b7280',enrolled:'#2fa36a'};
const STATUS_LABEL={active:'启用',inactive:'停用',available:'可用',enabled:'开启',disabled:'关闭',resigned:'离职',withdrawn:'退学',suspended:'休学',graduated:'已毕业',enrolled:'在读'};
const ROLE_COLOR={admin:'#b45043',teacher:'#2d5a8c',student:'#2fa36a'};
const ROLE_LABEL={admin:'管理员',teacher:'教师',student:'学生'};
function sChip(v){return v?chip(STATUS_LABEL[v]||v,STATUS_COLOR[v]||'#9aa1ab'):esc('—')}
const EFF_LABEL={ongoing:'进行中',not_started:'未开始',ended:'已结束',disabled:'已关闭',enabled:'开启'};
const EFF_COLOR={ongoing:'#2fa36a',not_started:'#e0902c',ended:'#b45043',disabled:'#9aa1ab',enabled:'#2fa36a'};
function effChip(v){return v?chip(EFF_LABEL[v]||v,EFF_COLOR[v]||'#9aa1ab'):esc('—')}
function rChip(v){return v?chip(ROLE_LABEL[v]||v,ROLE_COLOR[v]||'#9aa1ab'):esc('—')}
function tChip(v){return v?chip(TYPE_LABEL[v]||v,TYPE_COLOR[v]||'#9aa1ab'):esc('—')}

const GENDER_OPTS=[{v:'male',label:'男'},{v:'female',label:'女'}];
const TYPE_OPTS=Object.keys(TYPE_LABEL).map(v=>({v,label:TYPE_LABEL[v]}));
const CSTATUS_OPTS=[{v:'active',label:'启用'},{v:'inactive',label:'停用'}];
const RSTATUS_OPTS=[{v:'available',label:'可用'},{v:'inactive',label:'停用'}];
const EMP_OPTS=[{v:'active',label:'在职'},{v:'resigned',label:'离职'}];
const STU_OPTS=[{v:'enrolled',label:'在读'},{v:'suspended',label:'休学'},{v:'graduated',label:'已毕业'},{v:'withdrawn',label:'退学'}];
const SET_OPTS=[{v:'enabled',label:'开启'},{v:'disabled',label:'关闭'}];
const SEM_OPTS=[{v:'1',label:'第一学期'},{v:'2',label:'第二学期'}];

const MODULES={
  courses:{title:'课程管理',api:'/admin/courses',idKey:'courseId',search:'keyword',
    columns:[
      {label:'课程',html:r=>`<b>${esc(r.name)}</b><small>${esc(r.courseNo)}</small>`},
      {label:'类别',html:r=>esc(r.courseCategory||'—')},
      {label:'类型',html:r=>tChip(r.courseType)},
      {label:'学分',html:r=>esc(r.credits)},
      {label:'学时',html:r=>esc(r.hours)},
      {label:'专业',html:r=>esc(r.majorName?`${r.majorName}`:'—（公共课）')},
      {label:'状态',html:r=>sChip(r.courseStatus)},
      {label:'创建时间',html:r=>esc(r.createdAt)}
    ],
    fields:[
      {name:'courseNo',label:'课程号',type:'text',required:true,show:'create'},
      {name:'name',label:'课程名称',type:'text',required:true},
      {name:'credits',label:'学分',type:'number',step:'0.1',min:'0',required:true},
      {name:'hours',label:'总学时',type:'number',min:'1',required:true},
      {name:'courseCategory',label:'课程类别',type:'text',required:true,placeholder:'如 专业必修 / 通识必修'},
      {name:'courseType',label:'课程类型',type:'select',options:TYPE_OPTS,def:'theory'},
      {name:'majorId',label:'所属专业',type:'select',optionsRef:'majors',allowEmpty:true,emptyLabel:'— 公共课（不归属专业） —'},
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
      {label:'关联档案',html:r=>esc(r.studentId?`学生 #${r.studentId}`:r.employeeId?`教师 #${r.employeeId}`:'管理员')},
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
    return `<div class="roster-actions"><button class="mini ${dis?'':'danger'}" data-toggle="${r.userId}" data-status="${dis?'active':'disabled'}">${dis?'启用':'停用'}</button><button class="mini" data-pwd="${r.userId}">重置密码</button></div>`;
  }
  const edit=`<button class="mini" data-edit="${r[MODULES[key].idKey]}">编辑</button>`;
  return `<div class="roster-actions">${edit}</div>`;
}
function bindRowActions(key){
  const body=$(`#${key}-body`);
  body.querySelectorAll('[data-edit]').forEach(b=>b.onclick=()=>openForm(key,'edit',rowByKey(key,b.dataset.edit)));
  body.querySelectorAll('[data-del]').forEach(b=>b.onclick=()=>doDelete(key,b.dataset.del));
  body.querySelectorAll('[data-toggle]').forEach(b=>b.onclick=()=>toggleUser(b.dataset.toggle,b.dataset.status));
  body.querySelectorAll('[data-pwd]').forEach(b=>b.onclick=()=>openPwdForm(b.dataset.pwd));
}
function rowByKey(key,id){const body=$(`#${key}-body`);/* store rows on data attr is overkill; re-fetch is not needed because edit form only needs current values which render already used. */
  // We keep a cache of the last loaded rows per module.
  return (MODULES[key]._rows||[]).find(r=>String(r[MODULES[key].idKey])===String(id));}

async function loadModule(key,page){
  pages[key]=page||pages[key]||1;
  const cfg=MODULES[key];
  const q=new URLSearchParams({page:String(pages[key]),pageSize:'20'});
  if(cfg.search){const f=document.querySelector(`[data-filter="${key}"] [name="${cfg.search}"]`);if(f&&String(f.value).trim())q.set(cfg.search,String(f.value).trim())}
  try{const d=await request(`${cfg.api}?${q}`);cfg._rows=d.items||[];renderRows(key,d)}catch(e){notify(e.message,true)}
}

/* ---------- modal form ---------- */
function resolveOptions(field){
  if(field.options)return field.options;
  if(field.optionsRef==='majors')return refs.majors.map(m=>({v:m.majorId,label:`${m.majorName}（${m.majorNo}）`}));
  if(field.optionsRef==='departments')return refs.departments.map(d=>({v:d.departmentId,label:`${d.departmentName}（${d.departmentNo}）`}));
  return [];
}
async function openForm(key,mode,row){
  const cfg=MODULES[key];if(!cfg.fields)return;
  formCtx={key,mode,id:row?row[cfg.idKey]:null,row};
  $('#form-title').textContent=(mode==='edit'?'编辑':'新建')+cfg.title;
  $('#form-message').textContent='';
  const fields=cfg.fields.filter(f=>!f.show||f.show===mode);
  $('#form-fields').innerHTML=fields.map(f=>{
    if(f.type==='static'){
      const text=row&&row.username?`${row.username}${row.accountStatus?'（'+(row.accountStatus==='active'?'启用':'停用')+'）':''}`:'未关联（请在账号管理新建账号）';
      return `<label>${esc(f.label)}<input type="text" value="${esc(text)}" disabled></label>`;
    }
    let v=row?row[f.name]??'':(f.def??'');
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
function openPwdForm(userId){
  formCtx={key:'users',mode:'pwd',id:userId};
  $('#form-title').textContent='重置用户密码';
  $('#form-message').textContent='';
  $('#form-fields').innerHTML=`<label>新密码<input name="newPassword" type="text" required minlength="6" placeholder="至少 6 位"></label>`;
  $('#form-modal').classList.remove('hidden');
}
function closeForm(){$('#form-modal').classList.add('hidden');formCtx=null}
function collectFields(mode){
  const cfg=MODULES[formCtx.key];const payload={};
  $('#form-fields').querySelectorAll('[name]').forEach(el=>{
    const name=el.name,raw=el.value;
    if(el.disabled){return} // 只读展示字段不入参
    if(raw===''||raw==null){return}
    const f=cfg.fields?cfg.fields.find(x=>x.name===name):null;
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
    const payload=collectFields(mode);
    if(mode==='pwd'){await request(`/admin/users/${id}/password`,{method:'PUT',body:JSON.stringify(payload)});notify('密码已重置');}
    else if(mode==='edit'){await request(`${MODULES[key].api}/${id}`,{method:'PUT',body:JSON.stringify(payload)});notify('修改成功');}
    else{await request(MODULES[key].api,{method:'POST',body:JSON.stringify(payload)});notify('创建成功');}
    closeForm();loadModule(key,pages[key]);
  }catch(e){msg.textContent=e.message}
}
async function doDelete(key,id){
  const label={courses:'停用该课程',classrooms:'停用该教室',teachers:'将该教师标记为离职',students:'将该学生标记为退学'}[key]||'删除该记录';
  if(!confirm(`确认${label}？此为逻辑删除，可通过编辑改回状态。`))return;
  try{await request(`${MODULES[key].api}/${id}`,{method:'DELETE'});notify('操作成功');loadModule(key,pages[key])}catch(e){notify(e.message,true)}
}
async function toggleUser(userId,status){
  if(!confirm(status==='disabled'?'确认停用该账号？停用后将无法登录。':'确认启用该账号？'))return;
  try{await request(`/admin/users/${userId}/status`,{method:'PUT',body:JSON.stringify({status})});notify('操作成功');loadModule('users',pages.users)}catch(e){notify(e.message,true)}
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
    refs.majors=await request('/admin/majors');refs.departments=await request('/admin/departments');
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
