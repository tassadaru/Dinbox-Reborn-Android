/*
 * Dinbox Reborn for phones: what the TV build's favs.js does, for the native app's own screens. Put in front of
 * index.android.bundle by mk.sh; the app's code calls __DFX at a few places (see mk.sh).
 *  - Favourites (channels and films) are kept on the phone. The provider's list is followed (it is where the TV puts its
 *    favourites), but a reset or a renumbered list there does not lose them, and what you do on the phone stays.
 *  - Order: as in the channel list, by name, by date added, your own. Hold a channel for the menu.
 *  - Known channels that the provider put in no category are shown in one.
 *  - Language: Romanian (ro.json), or the one chosen in the menu.
 *  - Tells the player which HD channels have an SD version that can stand in, and which channels are sport.
 */
var __DFX = (function () {
    'use strict';
    var KEEP_DAYS = 90, FILMS = 'Filme și seriale', S = null, N = null, RAW = {}, ALL = [], CATS = [], SEEN = {}, SPORT = {}, asked = false, VID = {}, page = {}, LANG = 'en';
    var HOME = { 117: ['DW HD ENG', 'Știri'], 86: ['AMC', FILMS], 99: ['Diva', FILMS], 580: ['FILMBOX+love&crime', FILMS], 104: ['Film Cafe', FILMS], 579: ['Film Cafe HD', FILMS], 285: ['Maria TV', 'Religie'] };
    var SPORTY = /SPORT|PRO ARENA|\bDAZN\b|SETANTA|\bUFC\b|\bNBA\b|\bNFL\b|\bNHL\b|FIGHT|FOTBAL|FOOTBALL|MOTOGP|\bGOLF\b|TENNIS/;
    var FROM = 'ăâîșțşţáéíóöőúüűàèìòùäç', TO = 'aaiststaeiooouuuaeiouac';

    function now() { return Date.now(); }
    function yes(v) { return v === true || v === 1 || v === '1' || v === 'true'; }
    function plain(s) { return String(s == null ? '' : s).trim().replace(/\s+/g, ' ').toUpperCase(); }
    function flat(s) { return plain(String(s == null ? '' : s).toLowerCase().replace(/[^\u0000-\u007f]/g, function (c) { var i = FROM.indexOf(c); return i < 0 ? c : TO[i]; })); }
    function norm(s) { return flat(s).replace(/[^A-Z0-9+&]/g, ''); }
    function loose(s) { return norm(s).replace(/(FHD|UHD|HD|SD|4K|HEVC|BACKUP|BKP)+$/, ''); }
    function log(s) { try { N.log('DFX ' + s); } catch (e) { } }
    function use(n) {
        if (n) N = n;
        if (S || !N) return;
        try { S = N.lists ? JSON.parse(N.lists) : null; } catch (e) { S = null; }
        S = S && S.v === 1 ? S : { v: 1, first: true, f: {}, x: {}, b: [], mode: 'number', custom: [], films: {}, fx: {} };
    }
    function save() { try { N.save(JSON.stringify(S)); } catch (e) { } }
    function names(f, n) { if (n && f.n.indexOf(n) < 0) { f.n.unshift(n); f.n = f.n.slice(0, 3); } else if (n && f.n[0] !== n) { f.n.splice(f.n.indexOf(n), 1); f.n.unshift(n); } }
    function icon(u) { return String(u || '').split('?')[0]; }
    function fav(p, mine) { return { n: [String(p.name || '')], i: icon(p.icon), t: now(), m: mine ? 1 : 0 }; }

    // ------------------------------------------------------------------ favourites: channels
    /** A favourite whose channel moved: same number and a known name (or logo), else one channel with a known name, logo, or the HD version. */
    function follow(list) {
        var by = {}, ic = {}, lo = {}, moved = 0;
        list.forEach(function (p) { var a = norm(p.name), i = icon(p.icon), l = loose(p.name); (by[a] = by[a] || []).push(p); if (i) (ic[i] = ic[i] || []).push(p); (lo[l] = lo[l] || []).push(p); });
        Object.keys(S.f).forEach(function (id) {
            var f = S.f[id], p = RAW[id], known = f.n.map(norm);
            if (p && (known.indexOf(norm(p.name)) >= 0 || (f.i && f.i === icon(p.icon)))) { names(f, p.name); f.i = icon(p.icon); delete f.g; return; }
            var to = null;
            f.n.some(function (n) { var c = by[norm(n)]; if (c && c.length === 1) to = c[0]; return !!to; });
            if (!to && f.i && ic[f.i] && ic[f.i].length === 1) to = ic[f.i][0];
            if (!to && !p) f.n.some(function (n) { var c = lo[loose(n)]; if (c && c.length === 1) to = c[0]; return !!to; });
            if (to && !S.f[to.id]) {
                delete S.f[id]; names(f, to.name); f.i = icon(to.icon); delete f.g; S.f[to.id] = f; moved++;
                S.custom = S.custom.map(function (c) { return +c === +id ? +to.id : c; });
                log('favourites: ' + f.n[0] + ' is now channel ' + to.id + ' (was ' + id + ')');
            } else if (to) delete S.f[id];                                      // the new one is a favourite already
            else if (p) { delete S.f[id]; f.g = now(); S.f['old' + id + '.' + f.g] = f; }      // the number now belongs to another channel: ours waits for its return
            else if (!f.g) f.g = now();
            else if (now() - f.g > KEEP_DAYS * 864e5) delete S.f[id];
        });
        return moved;
    }
    function merge(list) {
        var p = {}, ids = [], i;
        list.forEach(function (c) { if (yes(c.is_favorited)) { p[c.id] = c; ids.push(+c.id); } });
        if (S.first) {
            delete S.first; ids.forEach(function (id) { S.f[id] = fav(p[id], false); });
            log('favourites: ' + ids.length + ' taken over from the provider');
        } else {
            var lost = S.b.filter(function (id) { return !p[id] && RAW[id]; }), reset = S.b.length >= 2 && lost.length * 2 >= S.b.length && (lost.length >= 3 || lost.length === S.b.length);
            follow(list);
            if (reset) log('favourites: the provider lost ' + lost.length + ' of ' + S.b.length + ', kept on this phone');
            else lost.forEach(function (id) { if (S.f[id] && !S.f[id].m) delete S.f[id]; });
            ids.forEach(function (id) { if (!S.f[id] && !S.x[id] && (S.b.indexOf(id) < 0 || reset)) S.f[id] = fav(p[id], false); });
        }
        for (i in S.x) if (!p[i]) delete S.x[i];                                 // the provider agrees by now
        S.b = ids; save();
    }
    function apply(be) {
        [be && be._programCategoryAllChannelListData, be && be._programCategoryChannelListData].forEach(function (l) { (l || []).forEach(function (c) { c.is_favorited = !!S.f[c.id]; }); });
    }
    function set(id, on, be) {
        id = +id; var p = RAW[id];
        if (on) { if (!S.f[id]) S.f[id] = fav(p || { name: '' }, true); S.f[id].m = 1; delete S.x[id]; }
        else { delete S.f[id]; S.x[id] = 1; S.custom = S.custom.filter(function (c) { return +c !== id; }); }
        save(); apply(be);
    }
    function order(l) {
        if (!S || S.mode === 'number') return l;
        var at = {}; l.forEach(function (c, i) { at[c.id] = i; });
        var rank = function (c) { var i = S.custom.indexOf(+c.id); return i < 0 ? 1e6 + at[c.id] : i; };
        return l.slice().sort(function (a, b) {
            if (S.mode === 'name') { var x = flat(a.name), y = flat(b.name); if (x !== y) return x < y ? -1 : 1; }
            if (S.mode === 'added') { var d = (S.f[b.id] ? S.f[b.id].t : 0) - (S.f[a.id] ? S.f[a.id].t : 0); if (d) return d; }
            if (S.mode === 'custom') { var r = rank(a) - rank(b); if (r) return r; }
            return at[a.id] - at[b.id];
        });
    }
    function favourites(be) { return order((be._programCategoryAllChannelListData || []).filter(function (c) { return !!S.f[c.id]; })); }

    // ------------------------------------------------------------------ hold a channel: the menu
    var MODES = [['number', 'Ca în lista de canale / As in the channel list'], ['name', 'După nume / By name'], ['added', 'Ultimele adăugate întâi / Newest first'], ['custom', 'Ordinea mea / My own order']];
    /** c = the channel, v = the list screen, M = its empty data provider, be = the app's Backend. */
    function hold(c, v, M, be) {
        use();
        if (!S || !N) return;
        var cat = null; try { cat = v.props.navigation.getParam('category', null); } catch (e) { }
        var inFavs = !!cat && cat.id === 'favorites', on = !!S.f[c.id];
        var items = ['Redă / Play', on ? 'Scoate de la favorite / Remove from favourites' : 'Adaugă la favorite / Add to favourites'];
        if (inFavs) items.push('Mută… / Move…', 'Sortează… / Sort…');
        var draw = function () { if (!inFavs) return; var l = favourites(be); try { v.setState({ dataProvider: l.length ? M.cloneWithRows(l) : null }); } catch (e) { } };
        N.pick(c.name, items, -1, function (i) {
            if (i === 0) v.onChannelPress(c.id, c.has_subscription);
            else if (i === 1) {
                set(c.id, !on, be);
                be.requestSettingsSave(on ? { unfavorite_channel: c.id } : { favorite_channel: c.id }, function () { }, function () { });
                N.toast(on ? c.name + ': scos de la favorite / removed' : c.name + ': adăugat la favorite / added');
                draw();
            } else if (i === 2) N.pick(c.name, ['Primul / First', 'Mai sus / Up', 'Mai jos / Down', 'Ultimul / Last'], -1, function (k) {
                if (k < 0) return;
                var ids = favourites(be).map(function (x) { return +x.id; }), at = ids.indexOf(+c.id), to = k === 0 ? 0 : k === 1 ? Math.max(0, at - 1) : k === 2 ? Math.min(ids.length - 1, at + 1) : ids.length - 1;
                if (at < 0) return;
                ids.splice(at, 1); ids.splice(to, 0, +c.id); S.custom = ids; S.mode = 'custom'; save(); draw();
            });
            else if (i === 3) N.pick('Favorite', MODES.map(function (m) { return m[1]; }), MODES.map(function (m) { return m[0]; }).indexOf(S.mode), function (k) {
                if (k < 0) return;
                if (MODES[k][0] === 'custom' && !S.custom.length) S.custom = favourites(be).map(function (x) { return +x.id; });
                S.mode = MODES[k][0]; save(); draw();
            });
        });
    }

    // ------------------------------------------------------------------ channel lists as they arrive
    function sdTwin(c) {
        var n = plain(c.name);
        if (!/ HD$/.test(n) || !usable(c)) return 0;
        var root = n.replace(/ HD$/, ''), hd = 0, sd = [];
        ALL.forEach(function (x) { var m = plain(x.name); if (m === n) hd++; if (m === root || m === root + ' SD') sd.push(x); });
        return hd === 1 && sd.length === 1 && usable(sd[0]) ? +sd[0].id : 0;
    }
    function usable(c) { return !yes(c.is_parent_control) && !(('has_subscription' in c) && !yes(c.has_subscription)); }
    function tell() { try { N.channels(JSON.stringify(ALL.map(function (c) { return [+c.id, sdTwin(c), SPORT[c.id] || SPORTY.test(flat(c.name)) ? 1 : 0, String(c.name || '')]; }))); } catch (e) { log('channels: ' + e); } }
    function catName(id) { for (var i = 0; i < CATS.length; i++) if (String(CATS[i].id) === String(id)) return CATS[i].name; return ''; }
    function filled(d, cat) {
        d.programs.forEach(function (c) { SEEN[c.id] = cat; });
        var name = flat(catName(cat));
        if (/SPORT/.test(name)) d.programs.forEach(function (c) { SPORT[c.id] = 1; });
        Object.keys(HOME).forEach(function (id) {
            var c = RAW[id];
            if (!c || SEEN[id] || flat(HOME[id][1]) !== name || flat(c.name) !== flat(HOME[id][0]) || !usable(c)) return;      // the provider's own choice wins
            d.programs.push(c);
        });
    }
    /** The provider's sports categories: asked once, quietly, so that the player knows its sports channels. */
    function askSport(be) {
        if (asked) return; asked = true;
        CATS.filter(function (c) { return /SPORT/.test(flat(c.name)); }).slice(0, 3).forEach(function (c) {
            fetch(be._buildQuery(be.PROGRAM_CATEGORY_CHANNEL_LIST_URL, { category_id: c.id })).then(function (r) { return r.json(); }).then(function (d) {
                if (+d.error || !d.programs) return;
                d.programs.forEach(function (x) { SEEN[x.id] = c.id; SPORT[x.id] = 1; }); tell();
            }).catch(function () { });
        });
    }
    return {
        use: use,
        /** The app's language, asked once while it loads. l = the phone's. */
        lang: function (l) { try { var n = nativeModuleProxy.DinboxFix; if (n && n.lang) return LANG = n.lang; } catch (e) { } return l; },
        /** The few texts that are not in the app's language table. */
        t: function (en, ro) { return LANG === 'ro' ? ro : en; },
        langCode: function () { return LANG.slice(0, 2).toUpperCase(); },
        langName: function () { return { ro: 'Română', en: 'English', ru: 'Русский', es: 'Español', uz: 'O‘zbek', be: 'Беларуская', am: 'Հայերեն' }[LANG] || 'English'; },
        pickLang: function (n) { var L = ['ro', 'en']; n.pick('Limba / Language', ['Română', 'English'], L.indexOf(LANG), function (k) { if (k >= 0 && L[k] !== LANG) n.language(L[k]); }); },
        version: function (n) { return n && n.version ? n.version : ''; },
        cats: function (l) { CATS = Array.isArray(l) ? l : []; },
        /** A channel list, before the app reads it. */
        list: function (d, cat, be, n) {
            try {
                use(n);
                if (!S || !d || +d.error || !Array.isArray(d.programs)) return d;
                if (!cat && d.programs.length) {
                    RAW = {}; ALL = d.programs; ALL.forEach(function (c) { RAW[c.id] = c; });
                    merge(ALL); tell(); setTimeout(function () { askSport(be); }, 4000);
                } else if (cat) filled(d, cat);
                d.programs.forEach(function (c) { c.is_favorited = S.f[c.id] ? 1 : 0; });
            } catch (e) { log('list: ' + e); }
            return d;
        },
        order: function (l) { try { return order(l); } catch (e) { return l; } },
        hold: function (c, v, M, be, n) { try { use(n); hold(c, v, M, be); } catch (e) { log('menu: ' + e); } },
        /** requestSettingsSave: true = the change is kept on this phone, whatever the provider answers. */
        saving: function (o, be, n) {
            use(n);
            if (!S || !o) return false;
            if ('favorite_channel' in o) { set(o.favorite_channel, true, be); return true; }
            if ('unfavorite_channel' in o) { set(o.unfavorite_channel, false, be); return true; }
            return false;
        },
        // ---------------------------------------------------------------- favourites: films
        films: function (d, q, n) {
            try {
                use(n);
                if (!S || !d || !Array.isArray(d.videos)) return d;
                d.videos.forEach(function (v) { VID[v.id] = v; });
                if (q && q.favorited_only) {
                    if (!q.page || +q.page <= 1) page = {};
                    d.videos = d.videos.filter(function (v) { page[v.id] = 1; return !S.fx[v.id]; });
                    if (d.videos.length < (+q.limit || 10)) for (var id in S.films) if (!page[id]) { page[id] = 1; d.videos.push(S.films[id].v); }      // the provider's last page: ours that it doesn't have
                }
                d.videos.forEach(function (v) { if (S.films[v.id]) v.is_favorited = 1; else if (S.fx[v.id]) v.is_favorited = 0; });
            } catch (e) { log('films: ' + e); }
            return d;
        },
        film: function (v) { try { if (S && v && v.id) { if (S.films[v.id]) v.is_favorited = 1; else if (S.fx[v.id]) v.is_favorited = 0; } } catch (e) { } return v; },
        filmSet: function (id, on, n) {
            try {
                use(n); if (!S) return;
                if (+on) { if (VID[id]) { S.films[id] = { v: VID[id], t: now() }; var k = Object.keys(S.films); if (k.length > 200) delete S.films[k[0]]; } delete S.fx[id]; }
                else { delete S.films[id]; S.fx[id] = 1; }
                save();
            } catch (e) { log('film: ' + e); }
        },
        _t: function () { return { S: S, RAW: RAW }; }
    };
})();
