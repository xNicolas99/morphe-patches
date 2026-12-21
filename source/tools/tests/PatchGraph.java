import app.morphe.patcher.patch.Patch;
import app.morphe.patcher.patch.PatchKt;
import java.io.File;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Walk the actual dependencies. The JSON catalog collapses unnamed nodes to their class names. */
public class PatchGraph {
    static final Set<Patch<?>> done = Collections.newSetFromMap(new IdentityHashMap<>());
    static final Set<Patch<?>> active = Collections.newSetFromMap(new IdentityHashMap<>());
    static int edges;

    static void visit(Patch<?> patch) {
        if (done.contains(patch)) return;
        if (!active.add(patch)) throw new AssertionError("Dependency cycle at " + patch);
        for (Patch<?> dependency : patch.getDependencies()) {
            visit(dependency);
            edges++;
        }
        active.remove(patch);
        done.add(patch);
    }

    public static void main(String[] args) {
        var roots = PatchKt.loadPatchesFromJar(Set.of(new File(args[0])));
        if (roots.isEmpty()) throw new AssertionError("No entry points");
        for (Patch<?> root : roots) visit(root);
        System.out.printf("%d public patches, %d distinct nodes, %d edges, no cycles%n", roots.size(), done.size(), edges);
    }
}
