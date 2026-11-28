package dev.rapbattle.battle;

import dev.rapbattle.Lang;

import java.util.List;
import java.util.Random;

/**
 * 6.43: how a battle is read. {@code hints} - every player line gets a hint word to use anywhere in it;
 * otherwise freestyle - no words, the player rhymes his own lines. {@code topic}: {@link #RANDOM} (picked and
 * announced when the battle starts), {@link #NONE} (no topic - pure freestyle) or 1..{@link #TOPICS}.
 */
public record BattleMode(boolean hints, int topic) {
	public static final int RANDOM = -1, NONE = 0;
	public static final BattleMode DEFAULT = new BattleMode(true, RANDOM);

	private static final List<String> RU = List.of(
		"высмеять шмот, броню и понты соперника",
		"чей это район и биом, кто здесь хозяин",
		"жёсткий личный разбор без тормозов и пощады",
		"кто лучше выживает: шахты, лава, Незер, смерти",
		"ферма, питомцы и жители: кто кого кормит и кто кого бросил",
		"кто круче строит: дома, базы и землянки");
	private static final List<String> EN = List.of(
		"roast the opponent's outfit, armor, and flex",
		"whose turf and biome this is, who runs the block",
		"brutal personal roast with no brakes and no mercy",
		"who survives better: mines, lava, the Nether, deaths",
		"farms, pets and villagers: who feeds whom and who abandoned whom",
		"who builds better: houses, bases and dirt huts");
	public static final int TOPICS = RU.size();

	public static BattleMode of(boolean hints, int topic) {
		int t = Math.max(RANDOM, Math.min(TOPICS, topic));
		return new BattleMode(hints, t);
	}

	/** RANDOM becomes a concrete topic; others stay as they are. */
	public static int resolve(int topic, Random rnd) {
		return topic == RANDOM ? 1 + rnd.nextInt(TOPICS) : topic;
	}

	/** The topic for the language model (empty for none). */
	public static String prompt(int topic, String lang) {
		if (topic < 1 || topic > TOPICS) return "";
		return (Lang.isRu(lang) ? RU : EN).get(topic - 1);
	}

	/** One line for the judge about the mode and the topic. */
	public static String judgeNote(boolean hints, int resolvedTopic, String lang) {
		boolean ru = Lang.isRu(lang);
		StringBuilder sb = new StringBuilder();
		if (!hints) {
			sb.append(ru
				? "Режим: ФРИСТАЙЛ — слов-подсказок нет, игрок читает что хочет и сам рифмует свои строки между собой: rhyme оценивай по тому, рифмуются ли его строки друг с другом (пустая подсказка = своя рифма)."
				: "Mode: FREESTYLE — there are no hint words; the player raps whatever he wants and rhymes his own bars: judge rhyme by whether his bars rhyme with each other (empty hint = own rhyme).");
		}
		String t = prompt(resolvedTopic, lang);
		if (!t.isEmpty()) {
			if (sb.length() > 0) sb.append(' ');
			sb.append(ru
				? "Игроки читают НА ТЕМУ «" + t + "»: строка мимо темы — meaning не выше 1, яркое попадание в тему — плюс."
				: "Players rap ON THE TOPIC \"" + t + "\": an off-topic bar gets meaning at most 1, a sharp on-topic bar deserves credit.");
		}
		return sb.toString();
	}
}
