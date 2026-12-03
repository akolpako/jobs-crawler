package io.github.akolpako.jobscrawler.domain.config;

import java.util.List;

/**
 * What a change of the title rules does to the stored titles, judged by the saved rules and by the changed ones.
 *
 * @param returns the titles the saved rules drop and the changed ones let through: the next collection sends their
 *                vacancies back to the queue
 * @param rejects the titles the saved rules let through and the changed ones drop; their vacancies stay as they are,
 *                the change drops such titles from the next collection on
 */
public record TitleRulesChange(int returns, int rejects) {

    public static TitleRulesChange between(TitleRules saved, TitleRules changed, List<StoredTitle> titles) {
        int returns = 0;
        int rejects = 0;
        for (StoredTitle title : titles) {
            boolean before = saved.passes(title.title());
            boolean after = changed.passes(title.title());
            if (!before && after) {
                returns++;
            }
            if (before && !after) {
                rejects++;
            }
        }
        return new TitleRulesChange(returns, rejects);
    }
}
