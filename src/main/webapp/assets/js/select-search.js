/*
 * Turns every <select data-search> into one combobox: a text box that shows the list below it and narrows it
 * as you type. Matching ignores case and Vietnamese accents ("binh" finds "Lê Thị Bình").
 * An option written "Name · details" shows the name in the box and the details on a second, smaller line of the list;
 * only the name is searched, so "an" does not find every "đến hạn".
 * The real <select> stays in the form, hidden, so the posted value is unchanged; set its value from a script
 * and fire "change" to update the box. Make the box readOnly to lock the choice: it then opens no list.
 */
(function () {
    function plain(text) {
        return text.normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/[đĐ]/g, 'd').toLowerCase();
    }

    document.querySelectorAll('select[data-search]').forEach(function (select, index) {
        var placeholder = select.options[0] && select.options[0].value === '' ? select.options[0].text : '';
        var wrap = document.createElement('div');
        var input = document.createElement('input');
        var list = document.createElement('ul');
        wrap.className = 'combo';
        input.className = 'combo-input';
        var hint = (placeholder || 'Chọn') + ' (gõ để tìm)';
        input.autocomplete = 'off';
        input.spellcheck = false;
        input.setAttribute('role', 'combobox');
        input.setAttribute('aria-autocomplete', 'list');
        input.setAttribute('aria-expanded', 'false');
        list.className = 'combo-list';
        list.id = 'combo-list-' + index;
        list.setAttribute('role', 'listbox');
        list.hidden = true;
        input.setAttribute('aria-controls', list.id);
        select.before(wrap);
        wrap.append(input, list, select);
        select.hidden = true;
        // The box carries "required", since the browser cannot point at a hidden select.
        input.required = select.required;
        select.required = false;

        var items = [];
        var active = -1;

        function parts(option) {
            var cut = option.text.indexOf(' · ');
            return cut < 0 ? [option.text, ''] : [option.text.slice(0, cut), option.text.slice(cut + 3)];
        }

        function sync() {
            var option = select.options[select.selectedIndex];
            var chosen = option && option.value !== '' ? option : null;
            input.value = chosen ? parts(chosen)[0] : '';
            input.title = chosen ? chosen.text : '';
            input.placeholder = hint;
            input.setCustomValidity(input.required && select.value === '' ? 'Vui lòng chọn trong danh sách.' : '');
        }

        function highlight(position) {
            items.forEach(function (item, i) { item.setAttribute('aria-selected', i === position); });
            active = position;
            if (items[position]) {
                input.setAttribute('aria-activedescendant', items[position].id);
                items[position].scrollIntoView({ block: 'nearest' });
            } else {
                input.removeAttribute('aria-activedescendant');
            }
        }

        function render(query) {
            list.replaceChildren();
            items = [];
            Array.from(select.options).forEach(function (option) {
                var text = parts(option);
                if (option.value === '' || !plain(text[0]).includes(query)) return;
                var item = document.createElement('li');
                item.id = list.id + '-' + items.length;
                item.setAttribute('role', 'option');
                var name = document.createElement('span');
                name.textContent = text[0];
                item.append(name);
                if (text[1]) {
                    var details = document.createElement('small');
                    details.textContent = text[1];
                    item.append(details);
                }
                item.dataset.value = option.value;
                // pointerdown keeps the focus in the box, so blur does not close the list first.
                item.addEventListener('pointerdown', function (event) { event.preventDefault(); pick(option.value); });
                list.append(item);
                items.push(item);
            });
            if (!items.length) {
                var empty = document.createElement('li');
                empty.className = 'combo-empty';
                empty.textContent = 'Không tìm thấy';
                list.append(empty);
            }
            // The chosen name stays marked; while typing, the first match is, so Enter picks it.
            var chosen = items.findIndex(function (item) { return item.dataset.value === select.value; });
            highlight(chosen >= 0 ? chosen : query && items.length ? 0 : -1);
        }

        function open(query) {
            render(query);
            list.hidden = false;
            input.setAttribute('aria-expanded', 'true');
        }

        function close() {
            list.hidden = true;
            input.setAttribute('aria-expanded', 'false');
            sync();
        }

        function pick(value) {
            select.value = value;
            select.dispatchEvent(new Event('change', { bubbles: true }));
            close();
        }

        // On focus the box empties for a new search and shows the chosen name as its hint; leaving restores it.
        // A click or a key opens the list; focus alone does not, so a popup does not open with a list over it.
        input.addEventListener('focus', function () {
            if (input.readOnly) return;
            input.placeholder = input.value || hint;
            input.value = '';
        });
        input.addEventListener('click', function () { if (list.hidden && !input.readOnly) open(''); });
        input.addEventListener('input', function () { open(plain(input.value.trim())); });
        input.addEventListener('blur', close);
        input.addEventListener('keydown', function (event) {
            if (input.readOnly) return;
            if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                event.preventDefault();
                if (list.hidden) open('');
                var step = event.key === 'ArrowDown' ? 1 : -1;
                highlight(Math.max(0, Math.min(items.length - 1, active + step)));
            } else if (event.key === 'Enter' && !list.hidden) {
                event.preventDefault();
                if (items[active]) pick(items[active].dataset.value);
            } else if (event.key === 'Escape' && !list.hidden) {
                event.preventDefault();
                close();
            }
        });
        select.addEventListener('change', sync);
        sync();
    });
})();
