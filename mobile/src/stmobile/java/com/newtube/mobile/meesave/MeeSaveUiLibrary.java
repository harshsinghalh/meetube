package com.newtube.mobile.meesave;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.newtube.mobile.downloads.DownloadItem;
import com.newtube.mobile.downloads.DownloadMenu;
import com.newtube.mobile.downloads.DownloadRegistry;
import com.newtube.mobile.ui.hable.HableViews;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Merges read-only snapshots for display. Each provider retains ownership of its actions. */
final class MeeSaveUiLibrary extends LinearLayout {
    private final MeeSaveActivity owner;
    private final DownloadRegistry registry;
    private final HableViews ui;
    private final MeeSave engine;
    private final Results adapter = new Results();
    private final TextView empty;
    private final ListView list;
    private List<MeeSave.Job> jobs = Collections.emptyList();
    private final ArrayList<Row> rows = new ArrayList<>();
    private int tab;
    private String query = "";

    MeeSaveUiLibrary(MeeSaveActivity owner, DownloadRegistry registry) {
        super(owner);
        this.owner = owner;
        this.registry = registry;
        this.ui = owner.ui;
        this.engine = owner.engine;
        setOrientation(VERTICAL);
        android.widget.EditText search = owner.field("Search downloads", 100);
        ui.add(this, search, 14);
        MeeSaveActivity.watch(search, text -> {
            query = text.trim().toLowerCase(Locale.ROOT);
            refresh();
        });
        empty = owner.note("");
        ui.add(this, empty, 16);
        list = new ListView(owner);
        list.setDivider(null);
        list.setDividerHeight(owner.dp(10));
        list.setPadding(0, owner.dp(12), 0, owner.dp(20));
        list.setClipToPadding(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,i,id) -> ((Row) v.getTag()).actions.run());
        addView(list, new LayoutParams(-1,0,1));
    }

    void jobs(List<MeeSave.Job> jobs) {
        this.jobs = jobs;
        refresh();
    }

    void show(int tab) {
        if (this.tab != tab) list.setSelection(0);
        this.tab = tab;
        refresh();
    }

    void refresh() {
        if (tab == 0) return;
        rows.clear();
        for (MeeSave.Job j : jobs) {
            if ((j.state == MeeSave.State.COMPLETED) != (tab == 2)) continue;
            String label = j.name == null || j.name.isEmpty() ? j.platform : j.name;
            String state = switch (j.state) {
                case AWAITING_SELECTION -> "Choose items";
                case FAILED -> "Failed · " + j.error;
                case PAUSED -> TextUtils.isEmpty(j.error) ? "Paused" : "Paused · " + j.error;
                case COMPLETED -> "Saved";
                default -> j.state.name().charAt(0) + j.state.name().substring(1).toLowerCase(Locale.ROOT);
            };
            add(new Row(label, MeeSaveActivity.platformLabel(j.platform), state, j.created, j.bytes, j.total, () -> actions(j)));
        }
        // The legacy registry can return other profiles' items to unrestricted users.
        String scope = com.newtube.mobile.Profiles.file("");
        for (DownloadItem item : registry.itemsNewestFirst()) {
            if (!scope.equals(item.profile)) continue;
            if (item.isDone() != (tab == 2)) continue;
            String state = switch (item.state) {
                case DownloadItem.STATE_DONE -> "Saved";
                case DownloadItem.STATE_FAILED -> "Failed";
                case DownloadItem.STATE_PAUSED -> "Paused";
                case DownloadItem.STATE_DOWNLOADING -> "Downloading";
                case DownloadItem.STATE_PROCESSING -> "Processing";
                default -> "Queued";
            };
            add(new Row(TextUtils.isEmpty(item.title) ? item.videoId : item.title, item.song ? "MeeTune" : "MeeTube",
                    state, item.createdAt, item.bytesDone, item.bytesTotal, () -> nativeActions(item)));
        }
        rows.sort((a,b) -> Long.compare(b.created,a.created));
        empty.setVisibility(rows.isEmpty() ? VISIBLE : GONE);
        empty.setText(!query.isEmpty() ? "No matching downloads." : tab == 1
                ? "Your queue is clear. New downloads and items waiting for a choice appear here."
                : "Your saved videos, music and images will appear here.");
        adapter.notifyDataSetChanged();
    }

    private void add(Row row) {
        if (query.isEmpty() || (row.name + " " + row.source + " " + row.state).toLowerCase(Locale.ROOT).contains(query))
            rows.add(row);
    }

    private void nativeActions(DownloadItem item) {
        if (!item.isDone()) { DownloadMenu.show(owner, item); return; }
        new AlertDialog.Builder(owner).setTitle(item.title).setItems(new String[]{"Play", "Manage download"},
                (d, index) -> {
                    if (index == 1) DownloadMenu.show(owner, item);
                    else {
                        Video v = Video.from(item.videoId);
                        v.title = item.title;
                        v.localUri = item.outputUri;
                        v.isMusic = item.song;
                        PlaybackPresenter.instance(owner).openVideo(v);
                    }
                }).show();
    }

    private void actions(MeeSave.Job j) {
        List<String> names = new ArrayList<>();
        List<Runnable> tasks = new ArrayList<>();
        switch (j.state) {
            case COMPLETED -> {
                names.add(j.mime.startsWith("image/") ? "View" : "Play");
                tasks.add(() -> MeeSaveEntry.play(owner, j));
                names.add("Share");
                tasks.add(() -> {
                    Intent share = new Intent(Intent.ACTION_SEND).setType(j.mime)
                            .putExtra(Intent.EXTRA_STREAM, j.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    share.setClipData(ClipData.newRawUri("Media", j.uri));
                    owner.startActivity(Intent.createChooser(share, "Share file"));
                });
                names.add("Delete file");
                tasks.add(() -> new AlertDialog.Builder(owner).setTitle("Delete file from device?")
                        .setMessage(j.name).setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Delete", (d,i) -> engine.delete(j.id, owner::message)).show());
            }
            case AWAITING_SELECTION -> {
                names.add("Choose items");
                tasks.add(() -> select(j));
            }
            case FAILED, PAUSED -> {
                names.add(j.state == MeeSave.State.FAILED ? "Retry" : "Resume");
                tasks.add(() -> engine.resume(j.id, owner::message));
            }
            case CANCELLED -> {}
            default -> {
                names.add("Pause");
                tasks.add(() -> engine.pause(j.id, owner::message));
            }
        }
        if (j.state == MeeSave.State.COMPLETED || j.state == MeeSave.State.CANCELLED || j.state == MeeSave.State.FAILED) {
            names.add(j.state == MeeSave.State.COMPLETED ? "Remove from list · keep file" : "Clear from history");
            tasks.add(() -> engine.forget(j.id, owner::message));
        } else {
            names.add("Cancel download");
            tasks.add(() -> engine.cancel(j.id, owner::message));
        }
        new AlertDialog.Builder(owner).setTitle(TextUtils.isEmpty(j.name) ? j.platform : j.name)
                .setItems(names.toArray(new String[0]), (d,i) -> {
                    try { tasks.get(i).run(); }
                    catch (RuntimeException unavailable) { owner.message("No compatible player or file available."); }
                }).show();
    }

    private void select(MeeSave.Job j) {
        boolean[] checked = new boolean[j.choices.size()];
        String[] labels = new String[checked.length];
        for (int i = 0; i < labels.length; i++) labels[i] = (i + 1) + "   " + j.choices.get(i);
        AlertDialog dialog = new AlertDialog.Builder(owner).setTitle("Choose media")
                .setMultiChoiceItems(labels, checked, (d,i,on) -> checked[i] = on)
                .setPositiveButton("Save",null).setNegativeButton(android.R.string.cancel,null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int[] selection = java.util.stream.IntStream.range(0, checked.length).filter(i -> checked[i]).toArray();
            if (selection.length == 0) { owner.message("Choose at least one item."); return; }
            dialog.dismiss();
            engine.select(j.id, selection, owner::message);
        });
    }

    private record Row(String name, String source, String state, long created, long bytes, long total, Runnable actions) {}

    private final class Results extends BaseAdapter {
        public int getCount() { return rows.size(); }
        public Object getItem(int i) { return rows.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout entry = (LinearLayout) recycled;
            if (entry == null) {
                entry = ui.box(true);
                int p = owner.dp(16);
                entry.setPadding(p,p,p,p);
                entry.setBackground(ui.pane(22,false));
                TextView title = ui.text("",16,ui.theme.ink);
                title.setTypeface(ui.strong);
                title.setMaxLines(2);
                title.setEllipsize(TextUtils.TruncateAt.END);
                ui.add(entry,title,0);
                ui.add(entry,owner.note(""),6);
                ui.add(entry,new ProgressBar(owner,null,android.R.attr.progressBarStyleHorizontal),6);
            }
            Row row = rows.get(position);
            entry.setTag(row);
            ((TextView) entry.getChildAt(0)).setText(row.name);
            String size = row.bytes <= 0 ? "" : "  ·  " + Formatter.formatShortFileSize(owner, row.bytes);
            ((TextView) entry.getChildAt(1)).setText(row.source + "  ·  " + row.state + size);
            ProgressBar bar = (ProgressBar) entry.getChildAt(2);
            bar.setVisibility(row.total > 0 && row.bytes < row.total && tab == 1 ? VISIBLE : GONE);
            if (bar.getVisibility() == VISIBLE) bar.setProgress((int) (100d * row.bytes / row.total));
            return entry;
        }
    }
}
