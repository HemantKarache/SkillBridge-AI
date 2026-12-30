package io.github.hemantkarache.skillbridge.catalogue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.stream.IntStream;

/** One immutable release. A bad reference or cycle invalidates the whole release. */
public final class ExerciseCatalogue {

	private final String revision;
	private final List<Exercise> published;
	private final Map<String, Integer> positions;
	private final List<Exercise> dependencyOrder;

	public ExerciseCatalogue(String revision, List<Exercise> exercises) {
		if (revision == null || revision.length() > 64 || !revision.matches("[a-z0-9]+(-[a-z0-9]+)*")) {
			throw new IllegalArgumentException("Invalid catalogue revision");
		}
		this.revision = revision;
		this.published = List.copyOf(exercises);
		var index = new HashMap<String, Integer>();
		for (int i = 0; i < published.size(); i++) {
			String key = published.get(i).key();
			if (index.putIfAbsent(key, i) != null) {
				throw new IllegalArgumentException("Duplicate exercise " + key);
			}
		}
		this.positions = Map.copyOf(index);
		this.dependencyOrder = sort();
	}

	public String revision() {
		return revision;
	}

	public Exercise exercise(String key) {
		Integer index = positions.get(key);
		if (index == null) {
			throw new IllegalArgumentException("Unknown exercise " + key + " in " + revision);
		}
		return published.get(index);
	}

	public List<Exercise> published() {
		return published;
	}

	public List<Exercise> dependencyOrder() {
		return dependencyOrder;
	}

	// Kahn's algorithm. The smallest published position wins every time a task becomes ready.
	private List<Exercise> sort() {
		int size = published.size();
		int[] remaining = new int[size];
		var dependants = new ArrayList<List<Integer>>(size);
		var ready = new PriorityQueue<Integer>();
		for (int i = 0; i < size; i++) {
			dependants.add(new ArrayList<>());
		}
		for (int i = 0; i < size; i++) {
			Exercise exercise = published.get(i);
			for (String key : exercise.prerequisites()) {
				Integer parent = positions.get(key);
				if (parent == null) {
					throw new IllegalArgumentException(exercise.key() + " needs unknown exercise " + key);
				}
				dependants.get(parent).add(i);
				remaining[i]++;
			}
			if (remaining[i] == 0) {
				ready.add(i);
			}
		}

		var result = new ArrayList<Exercise>(size);
		while (!ready.isEmpty()) {
			int next = ready.remove();
			result.add(published.get(next));
			for (int child : dependants.get(next)) {
				if (--remaining[child] == 0) {
					ready.add(child);
				}
			}
		}
		if (result.size() != size) {
			var blocked = IntStream.range(0, size).filter(i -> remaining[i] > 0)
					.mapToObj(published::get).toList();
			throw new DependencyCycle(blocked.stream().map(Exercise::key).toList(),
					blocked.stream().map(Exercise::title).toList());
		}
		return List.copyOf(result);
	}

	/** Includes downstream exercises that cannot start, as well as the cycle itself. */
	public static final class DependencyCycle extends IllegalArgumentException {

		private final List<String> blockedKeys;
		private final List<String> blockedTitles;

		private DependencyCycle(List<String> blockedKeys, List<String> blockedTitles) {
			super("Exercise dependency cycle blocks " + blockedKeys);
			this.blockedKeys = blockedKeys;
			this.blockedTitles = blockedTitles;
		}

		List<String> blockedTitles() {
			return blockedTitles;
		}

		public List<String> blockedKeys() {
			return blockedKeys;
		}
	}
}
