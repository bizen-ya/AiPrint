package org.bizen.aiprint.doc;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Texte partagé par une autre application. Une liste à cocher, de Google Keep par exemple, devient une vraie liste. */
public final class SharedText {
    /** Début d'une ligne cochée dans un élément « liste ». Une ligne sans marque n'est pas cochée. */
    public static final String CHECKED = "[x] ";

    private static final Pattern BOX = Pattern.compile("[\\s\\u200B]*(?:[-*•]\\s*)?(\\[\\s?]|\\[[xX✓✔]]|[☐☑☒✅✓✔⬜])\\uFE0F?\\s*(.*)");
    private static final Pattern BULLET = Pattern.compile("\\s*[-*•]\\s+(.*)");

    private SharedText() {}

    /** Les éléments à ajouter au ticket. {@code title} peut être null. */
    public static List<Block> blocks(String title, String text) {
        List<String> head = new ArrayList<>(), items = new ArrayList<>();
        boolean list = false;
        for (String line : text.trim().split("\\r?\\n")) {
            Matcher m = BOX.matcher(line);
            boolean box = m.matches();
            list |= box;
            if (box) {
                if (!m.group(2).trim().isEmpty()) items.add(("[☐⬜".indexOf(m.group(1).charAt(0)) >= 0 && !m.group(1).matches("\\[[xX✓✔]]") ? "" : CHECKED) + m.group(2).trim());
            } else if (!line.trim().isEmpty()) (list ? items : head).add(line.trim());
        }
        List<Block> out = new ArrayList<>();
        if (items.isEmpty()) {
            Block b = new Block(Block.Type.TEXT);
            b.text = text.trim();
            out.add(b);
            return out;
        }
        if (title != null && !title.trim().isEmpty() && !head.contains(title.trim())) head.add(0, title.trim());
        if (!head.isEmpty()) {
            Block t = new Block(Block.Type.TEXT);
            t.text = String.join("\n", head);
            t.bold = true;
            t.size = 52;
            out.add(t);
        }
        Block l = new Block(Block.Type.LIST);
        l.text = String.join("\n", items);
        // Ce qui est déjà coché ne s'imprime pas ; un bouton de la liste permet de le réafficher.
        if (l.text.contains(CHECKED)) l.style = Block.HIDE_CHECKED;
        out.add(l);
        return out;
    }

    /** Le même texte en liste à cocher, une case par ligne. */
    public static Block toList(Block text) {
        Block l = text.copy(Block.Type.LIST);
        List<String> lines = new ArrayList<>();
        for (String line : text.text.split("\\r?\\n")) {
            Matcher m = BULLET.matcher(line);
            if (!line.trim().isEmpty()) lines.add(m.matches() ? m.group(1) : line.trim());
        }
        l.text = String.join("\n", lines);
        l.inverted = false;
        l.align = Block.LEFT;
        return l;
    }
}
