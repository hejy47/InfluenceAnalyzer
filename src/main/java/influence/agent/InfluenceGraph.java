package influence.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class InfluenceGraph {
    final List<String> influencers;
    final List<String> influencees;
    final boolean seedFound;
    final int eventCount;
    final String hint;

    InfluenceGraph(List<String> influencers, List<String> influencees, boolean seedFound, int eventCount, String hint) {
        this.influencers = Collections.unmodifiableList(new ArrayList<String>(influencers));
        this.influencees = Collections.unmodifiableList(new ArrayList<String>(influencees));
        this.seedFound = seedFound;
        this.eventCount = eventCount;
        this.hint = hint == null ? "" : hint;
    }
}
