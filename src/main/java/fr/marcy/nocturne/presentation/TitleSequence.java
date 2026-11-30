package fr.marcy.nocturne.presentation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;

/** One announcement sequence per player. Keep a short backlog so old phases don't obscure play. */
final class TitleSequence {
    static final int PAGE_TICKS = 76;
    private static final int MAX_PENDING = 3;
    record Page(Component title, Component subtitle) {}
    private final ArrayDeque<Page> pending = new ArrayDeque<>();

    static List<Page> pages(Component title, Component subtitle) {
        var headings = TextLayout.wrap(title, TextLayout.TITLE);
        var captions = TextLayout.wrap(subtitle, TextLayout.SUBTITLE);
        List<Page> pages = new ArrayList<>();
        for (int i = 0; i < Math.max(headings.size(), captions.size()); i++) {
            pages.add(new Page(headings.get(Math.min(i, headings.size() - 1)),
                    i < captions.size() ? captions.get(i) : Component.empty()));
        }
        return List.copyOf(pages);
    }

    boolean enqueue(List<Page> pages) {
        if (pages.size() > MAX_PENDING - pending.size()) return false;
        pending.addAll(pages);
        return true;
    }

    Page next() { return pending.poll(); }
}
