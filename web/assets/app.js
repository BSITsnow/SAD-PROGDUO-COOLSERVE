// Add / remove item rows on the sale and job forms; confirm dangerous actions.
document.addEventListener('click', function (e) {
  var t = e.target;
  if (t.matches('[data-add-row]')) {
    var box = document.getElementById(t.dataset.addRow), row = box.querySelector('.item-row').cloneNode(true);
    row.querySelectorAll('input').forEach(function (i) { i.value = i.type === 'number' ? 1 : ''; });
    row.querySelectorAll('select').forEach(function (s) { s.selectedIndex = 0; });
    box.appendChild(row);
  }
  if (t.matches('[data-del-row]')) { var rows = t.closest('.items').querySelectorAll('.item-row'); if (rows.length > 1) t.closest('.item-row').remove(); }
  if (t.matches('[data-confirm]') && !confirm(t.dataset.confirm)) e.preventDefault();
});
document.addEventListener('change', function (e) {
  if (e.target.matches('select[name="item_id[]"]')) updateTotal();
  if (e.target.matches('input[name="qty[]"]')) updateTotal();
});
function updateTotal() {
  var el = document.getElementById('total'); if (!el) return; var sum = 0;
  document.querySelectorAll('.item-row').forEach(function (r) {
    var s = r.querySelector('select'), q = r.querySelector('input[name="qty[]"]');
    if (s && s.selectedOptions[0] && s.value) sum += parseFloat(s.selectedOptions[0].dataset.price || 0) * (parseInt(q.value) || 0);
  });
  el.textContent = '₱' + sum.toLocaleString('en-PH', {minimumFractionDigits: 2, maximumFractionDigits: 2});
}
