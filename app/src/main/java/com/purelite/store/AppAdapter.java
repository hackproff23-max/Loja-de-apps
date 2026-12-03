package com.purelite.store;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class AppAdapter extends RecyclerView.Adapter<AppAdapter.VH> {
    private final int layout;
    private final List<AppItem> items = new ArrayList<>();
    public AppAdapter(int layout) { this.layout = layout; }
    public void set(List<AppItem> list) { items.clear(); items.addAll(list); notifyDataSetChanged(); }
    public void addAll(List<AppItem> list) { int start = items.size(); items.addAll(list); notifyItemRangeInserted(start, list.size()); }
    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }
    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        final AppItem it = items.get(position);
        h.name.setText(it.name);
        if (h.sub != null) {
            boolean warning = !it.note.isEmpty();
            boolean syntheticId = it.pkg == null || it.pkg.isEmpty() || it.pkg.startsWith("playmods_");
            h.sub.setVisibility(warning || !syntheticId ? View.VISIBLE : View.GONE);
            if (warning || !syntheticId) {
                h.sub.setText(warning ? it.note : it.pkg);
                h.sub.setTextColor(android.graphics.Color.parseColor(warning ? "#C62828" : "#757575"));
            }
        }
        ImageLoader.load(h.itemView.getContext(), it.icon, h.icon);
        h.itemView.setOnClickListener(v -> {
            Context c = v.getContext();
            Intent i = new Intent(c, DetailActivity.class);
            i.putExtra("name", it.name);
            i.putExtra("icon", it.icon);
            i.putExtra("path", it.path);
            i.putExtra("pkg", it.pkg);
            i.putExtra("note", it.note);
            c.startActivity(i);
        });
    }
    @Override public int getItemCount() { return items.size(); }
    static class VH extends RecyclerView.ViewHolder {
        final ImageView icon; final TextView name; final TextView sub;
        VH(View v) { super(v); icon=v.findViewById(R.id.icon); name=v.findViewById(R.id.name); sub=v.findViewById(R.id.sub); }
    }
}