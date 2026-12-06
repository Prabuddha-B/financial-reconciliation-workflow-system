(() => {
 'use strict';
 const ready = () => {
  let sequence = 0;
  const id = prefix => prefix + '-' + (++sequence);
  const navigation = document.querySelector('nav.frwss-nav');
  const content = document.querySelector('main')
   || Array.from(document.body.children).find(element =>
    element.matches('.container, .container-fluid, .message-workspace'));
  if (navigation && content) {
   if (!content.id) content.id = 'workspace-main';
   content.setAttribute('tabindex', '-1');
   const skip = document.createElement('a');
   skip.className = 'ux-skip-link';
   skip.href = '#' + content.id;
   skip.textContent = 'Skip to main content';
   if (content.tagName !== 'MAIN') content.setAttribute('role', 'main');
   skip.addEventListener('click', event => {
    event.preventDefault();
    content.focus();
    content.scrollIntoView({ block: 'start' });
   });
   navigation.before(skip);
  }
  // Connect visible labels and help text without changing submitted names or values.
  document.querySelectorAll('label:not([for])').forEach(label => {
   const group = label.parentElement;
   const field = group.querySelector('input:not([type="hidden"]),select,textarea');
   if (!field) return;
   if (!field.id) field.id = id('field');
   label.htmlFor = field.id;
  });
  document.querySelectorAll('input,select,textarea').forEach(field => {
   if (field.type === 'hidden') return;
   const help = field.parentElement.querySelector('.form-text,.invalid-feedback');
   if (help) { if(!help.id) help.id=id('help'); field.setAttribute('aria-describedby', [field.getAttribute('aria-describedby'),help.id].filter(Boolean).join(' ')); }
   if (/pin/i.test(field.name || field.id)) field.inputMode='numeric';
  });
  document.querySelectorAll('.role-card[onclick]').forEach(card => {
   card.tabIndex = 0;
   card.setAttribute('role', 'button');
   const update = () => card.setAttribute('aria-pressed', String(card.classList.contains('selected')));
   new MutationObserver(update).observe(card, { attributes: true, attributeFilter: ['class'] });
   update();
   card.addEventListener('keydown', event => {
    if (event.key !== 'Enter' && event.key !== ' ') return;
    event.preventDefault();
    card.click();
   });
  });
  // Password visibility controls retain the original value and validation rules.
  document.querySelectorAll('input[type="password"]').forEach(field => {
   if (field.parentElement.querySelector('button') || field.parentElement.classList.contains('input-group')) return;
   const wrap=document.createElement('div');wrap.className='ux-password-wrap';field.before(wrap);wrap.append(field);
   const button=document.createElement('button');button.type='button';button.className='btn btn-outline-secondary btn-sm';button.textContent='Show';button.setAttribute('aria-label','Show '+(/pin/i.test(field.name||field.id)?'PIN':'password'));button.setAttribute('aria-pressed','false');
   button.addEventListener('click',()=>{const show=field.type==='password';field.type=show?'text':'password';button.textContent=show?'Hide':'Show';button.setAttribute('aria-pressed',String(show));button.setAttribute('aria-label',(show?'Hide ':'Show ')+(/pin/i.test(field.name||field.id)?'PIN':'password'));});wrap.append(button);
  });
  document.querySelectorAll('.alert-success,.alert-danger,[id$="Result"],[id$="Status"]').forEach(el=>{if(!el.hasAttribute('aria-live'))el.setAttribute('aria-live','polite');});
  // Accessible browsing for upload drop areas, with file-size feedback.
  document.querySelectorAll('#dropArea,#bulkDropArea').forEach(area=>{
   const input=area.querySelector('input[type="file"]');if(!input)return;
   area.tabIndex=0;area.setAttribute('role','button');area.setAttribute('aria-label','Choose a file to upload');
   area.addEventListener('keydown',e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();input.click();}});
   input.addEventListener('invalid',()=>area.focus());

  });
  // Search only the currently loaded rows; no server filters or records are changed.
  document.querySelectorAll('table').forEach(table=>{
   if (table.closest('.modal,.offcanvas') || !table.tBodies.length) return;
   let wrap=table.closest('.table-responsive');if(!wrap){wrap=document.createElement('div');table.before(wrap);wrap.append(table);}wrap.classList.add('ux-table-wrap');wrap.tabIndex=0;wrap.setAttribute('role','region');wrap.setAttribute('aria-label','Scrollable record table');
   if (table.tBodies[0].rows.length < 4 && !table.dataset.stateFilter) return;
   const toolbar=document.createElement('div');toolbar.className='ux-table-toolbar';
   const label=document.createElement('label');label.textContent='Find in this table';const search=document.createElement('input');search.type='search';search.className='form-control form-control-sm';search.id=id('table-search');label.htmlFor=search.id;search.placeholder='Search loaded records';
   const clear=document.createElement('button');clear.type='button';clear.className='btn btn-sm btn-outline-secondary';clear.textContent='Clear';
   const output=document.createElement('output');output.setAttribute('aria-live','polite');toolbar.append(label,search,clear,output);wrap.before(toolbar);
   const empty=document.createElement('p');empty.className='ux-empty-search';empty.textContent='No loaded records match. Clear the search to see all rows.';empty.hidden=true;wrap.after(empty);
   const state = document.createElement('select');
   if (table.dataset.stateFilter) {
    state.className = 'form-select form-select-sm w-auto';
    state.setAttribute('aria-label', 'Workflow state');
    state.add(new Option('All states', ''));
    for (const value of ['ENTERED', 'REVIEWED', 'VERIFIED', 'REJECTED']) {
     state.add(new Option(value[0] + value.slice(1).toLowerCase(), value));
    }
    toolbar.insertBefore(state, clear);
   }
   const pageSizes = [25, 50, 100];
   const getRows = () => Array.from(table.tBodies[0].rows)
    .filter(row => !row.querySelector('td[colspan]'));
   // Bulk selection and editable tables retain their existing row behavior.
   const canPage = getRows().length > pageSizes[0] && !table.querySelector('input,select,textarea');
   const pager = document.createElement('div');
   pager.className = 'ux-table-toolbar ux-table-pager';
   const size = document.createElement('select');
   size.className = 'form-select form-select-sm w-auto';
   size.setAttribute('aria-label', 'Rows per page');
   pageSizes.forEach(value => size.add(new Option(value + ' rows', value)));
   const previous = document.createElement('button');
   const next = document.createElement('button');
   for (const button of [previous, next]) {
    button.type = 'button';
    button.className = 'btn btn-sm btn-outline-secondary';
   }
   previous.textContent = 'Previous';
   next.textContent = 'Next';
   const position = document.createElement('output');
   position.setAttribute('aria-live', 'polite');
   if (canPage) {
    pager.append(size, previous, next, position);
    wrap.after(pager);
   }
   let page = 0;
   function renderRows() {
    const rows = getRows();
    const query = search.value.trim().toLowerCase();
    const matches = rows.filter(row => row.textContent.toLowerCase().includes(query)
     && (!state.value || row.dataset.state === state.value));
    const limit = canPage ? Number(size.value) : Math.max(matches.length, 1);
    const pages = Math.max(1, Math.ceil(matches.length / limit));
    page = Math.max(0, Math.min(page, pages - 1));
    const start = page * limit;
    const visible = new Set(matches.slice(start, start + limit));
    rows.forEach(row => { row.hidden = !visible.has(row); });
    output.textContent = matches.length + ' of ' + rows.length + ' loaded records match';
    empty.hidden = matches.length !== 0;
    previous.disabled = page === 0;
    next.disabled = page >= pages - 1;
    position.textContent = matches.length
     ? (start + 1) + '?' + Math.min(start + limit, matches.length) + ' of ' + matches.length
     : '0 records';
   }
   function resetPage() {
    page = 0;
    renderRows();
   }
   search.addEventListener('input', resetPage);
   state.addEventListener('change', resetPage);
   size.addEventListener('change', resetPage);
   previous.addEventListener('click', () => { page--; renderRows(); if (previous.disabled) next.focus(); });
   next.addEventListener('click', () => { page++; renderRows(); if (next.disabled) previous.focus(); });
   clear.addEventListener('click', () => {
    search.value = '';
    state.value = '';
    resetPage();
    search.focus();
   });
   renderRows();
   const hint=document.createElement('p');hint.className='ux-table-hint';hint.textContent='Scroll horizontally to view additional columns on smaller screens.';wrap.after(hint);
  });
  // Notification filtering uses the existing read marker and type labels.
  const notifications=Array.from(document.querySelectorAll('.notification-card')).filter(el=>el.querySelector('.notification-card-title'));
  if(notifications.length){
   const bar=document.createElement('div');bar.className='ux-table-toolbar mb-3';
   const search=document.createElement('input');search.type='search';search.className='form-control';search.placeholder='Search notifications';search.setAttribute('aria-label','Search notifications');
   const state=document.createElement('select');state.className='form-select w-auto';state.setAttribute('aria-label','Read status');['All','Unread','Read'].forEach(text=>state.add(new Option(text,text)));
   const type=document.createElement('select');type.className='form-select w-auto';type.setAttribute('aria-label','Notification type');type.add(new Option('All types',''));new Set(notifications.map(el=>el.querySelector('.notification-type')?.textContent.trim()).filter(Boolean)).forEach(text=>type.add(new Option(text,text)));
   const output=document.createElement('output');output.setAttribute('aria-live','polite');bar.append(search,state,type,output);(notifications[0].closest(".notification-group") || notifications[0]).before(bar);
   const filter=()=>{let count=0;notifications.forEach(el=>{const unread=!!el.querySelector('.notification-new');const show=el.textContent.toLowerCase().includes(search.value.toLowerCase())&&(state.value==='All'||(state.value==='Unread')===unread)&&(!type.value||el.querySelector('.notification-type')?.textContent.trim()===type.value);el.hidden=!show;if(show)count++;});document.querySelectorAll('.notification-group').forEach(group=>{
    group.hidden=!group.querySelector('.notification-card:not([hidden])');
    if ((search.value || state.value !== 'All' || type.value) && !group.hidden) group.open=true;
   });output.textContent=count+' notifications'+(count?'':' — clear filters to see more');};[search,state,type].forEach(el=>el.addEventListener('input',filter));filter();
  }
  // Explain report selections and detect reversed date ranges before submission.
  if(location.pathname.includes('/report')) document.querySelectorAll('form').forEach(form=>{
   if(!form.querySelector('[name="reportType"]'))return;
   const summary=document.createElement('div');summary.className='ux-summary';summary.setAttribute('aria-live','polite');form.append(summary);
   const update=()=>{summary.textContent='Export selection: '+Array.from(form.querySelectorAll('select')).map(s=>s.selectedOptions[0]?.textContent.trim()).filter(Boolean).join(' · ');const from=form.querySelector('[name="dateFrom"]'),to=form.querySelector('[name="dateTo"]');if(from&&to)to.setCustomValidity(from.value&&to.value&&from.value>to.value?'End date must be on or after the start date.':'');};form.addEventListener('change',update);update();
  });
  // Visually align differences in the existing candidate comparison.
  if(document.querySelector('[data-candidate-comparison]')){
   const headings=Array.from(document.querySelectorAll('h6'));const left=headings.find(el=>/Orphan Record/.test(el.textContent));const right=headings.find(el=>/Candidate Record/.test(el.textContent));
   if(left&&right){const a=left.nextElementSibling?.querySelectorAll('.fw-semibold'),b=right.nextElementSibling?.querySelectorAll('.fw-semibold');if(a&&b)a.forEach((el,i)=>{if(b[i]&&i > 0 && el.textContent.trim()!==b[i].textContent.trim()){[el,b[i]].forEach(item=>{item.classList.add('ux-difference');const note=document.createElement('span');note.className='ux-difference-note';note.textContent='Different value';item.after(note);});}});}
  }
  // Give ambiguous return links a destination-specific label.
  document.querySelectorAll('a').forEach(link=>{if(link.closest('nav') || link.textContent.trim()!=='Dashboard')return;const names={'/reconciliation':'Reconciliation dashboard','/admin/dashboard':'Admin dashboard','/ingestion':'Ingestion dashboard','/':'Home dashboard'};const name=names[new URL(link.href,location.href).pathname];if(name){Array.from(link.childNodes).filter(n=>n.nodeType===3).forEach(n=>n.textContent='');link.append(document.createTextNode(' '+name));}});
 };
 document.addEventListener('invalid',event=>{
  const field=event.target;if(!field.matches('input,select,textarea'))return;
  field.classList.add('ux-invalid-field');field.setAttribute('aria-invalid','true');
  let error=field.parentElement.querySelector('.ux-field-error');if(!error){error=document.createElement('div');error.className='ux-field-error';error.id='error-'+(field.id||Math.random().toString(36).slice(2));error.setAttribute('role','status');field.after(error);field.setAttribute('aria-describedby',[field.getAttribute('aria-describedby'),error.id].filter(Boolean).join(' '));}error.textContent=field.validationMessage;
 },true);
 document.addEventListener('input',event=>{const field=event.target;if(!field.matches('input,select,textarea')||!field.validity.valid)return;field.classList.remove('ux-invalid-field');field.removeAttribute('aria-invalid');const error=field.parentElement.querySelector('.ux-field-error');if(error)error.textContent='';});
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',ready);else ready();
})();