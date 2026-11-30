import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

// Запуск: java --add-opens java.base/java.util=ALL-UNNAMED UntreeifyTest.java
// Программа ищет случай, когда remove() превращает красно-чёрное дерево в bucket в длинную цепочку.
public class UntreeifyTest {

    // Сколько случайных наборов ключей проверить.
    private static final int TRIAL_COUNT = 200_000;

    // Начальная ёмкость HashMap: 64 bucket, при такой ёмкости HashMap строит дерево, а не удваивает массив.
    private static final int MAP_CAPACITY = 64;

    // Одинаковый hashCode() у всех ключей, поэтому все ключи попадают в один bucket.
    private static final int SHARED_HASH = 1;

    // Минимальное число ключей в наборе: на 9-м ключе цепочка из 8 узлов превращается в дерево.
    private static final int MIN_KEY_COUNT = 9;

    // Сколько ключей можно добавить сверх минимума: в наборе от 9 до 38 ключей.
    private static final int EXTRA_KEY_RANGE = 30;

    // Ключ, который заведомо отсутствует в наборе: им проверяем, что put снова строит дерево.
    private static final int EXTRA_KEY_VALUE = 100_000;

    // Поле HashMap.table: внутренний массив bucket.
    private static Field tableField;

    // Поле HashMap.Node.next: ссылка на следующий узел цепочки.
    private static Field nextField;

    // Поле HashMap.Node.key: ключ, который хранит узел.
    private static Field keyField;

    // Поле HashMap.TreeNode.left: левый потомок в дереве.
    private static Field leftField;

    // Поле HashMap.TreeNode.right: правый потомок в дереве.
    private static Field rightField;

    // Поле HashMap.TreeNode.red: цвет узла, true значит красный.
    private static Field redField;

    // Поле HashMap.TreeNode.parent: родитель узла в дереве.
    private static Field parentField;

    // Ключ с одинаковым hashCode(). Comparable задаёт порядок узлов в красно-чёрном дереве.
    static final class Key implements Comparable<Key> {

        // Число, по которому ключи различаются и сравниваются.
        private final int value;

        // Создаёт ключ с заданным числом.
        Key(int value) {
            this.value = value;
        }

        // Возвращает одно и то же число для любого ключа, чтобы все ключи легли в один bucket.
        @Override
        public int hashCode() {
            return SHARED_HASH;
        }

        // Ключи равны, если у них одинаковое число value.
        @Override
        public boolean equals(Object other) {
            return other instanceof Key otherKey && otherKey.value == value;
        }

        // Порядок в дереве: меньшее число левее, большее правее.
        @Override
        public int compareTo(Key other) {
            return Integer.compare(value, other.value);
        }

        // Печатает ключ как его число.
        @Override
        public String toString() {
            return String.valueOf(value);
        }
    }

    public static void main(String[] args) throws Exception {
        // Открывает доступ к закрытым полям HashMap, Node и TreeNode через reflection.
        openHashMapFields();

        // Генератор случайных чисел с фиксированным seed: результат одинаковый при каждом запуске.
        Random random = new Random(42);

        // Индекс массива: длина цепочки после untreeify. Значение: сколько раз такая длина встретилась.
        int[] chainLengthCounts = new int[MAP_CAPACITY];

        // Самая длинная цепочка, найденная после remove().
        int longestChain = 0;

        // Форма дерева перед remove(), который дал самую длинную цепочку.
        String longestChainTreeShape = null;

        // Все put и remove, которые привели к самой длинной цепочке. Нужны, чтобы повторить случай.
        List<Integer> longestChainOperations = null;

        for (int trial = 0; trial < TRIAL_COUNT; trial++) {
            // Новая HashMap на 64 bucket для каждого набора.
            HashMap<Key, Integer> map = new HashMap<>(MAP_CAPACITY);

            // Журнал операций: число k значит put(k), число -k-1 значит remove(k).
            List<Integer> operations = new ArrayList<>();

            // Сколько ключей в этом наборе: от 9 до 38.
            int keyCount = MIN_KEY_COUNT + random.nextInt(EXTRA_KEY_RANGE);

            // Числа ключей: 0, 10, 20 и так далее.
            List<Integer> keyValues = new ArrayList<>();

            for (int index = 0; index < keyCount; index++) {
                keyValues.add(index * 10);
            }

            // Случайный порядок вставки даёт деревья разной формы.
            Collections.shuffle(keyValues, random);

            for (int keyValue : keyValues) {
                // Кладёт ключ в HashMap; после 8-го ключа bucket становится деревом.
                map.put(new Key(keyValue), keyValue);

                // Записывает put в журнал.
                operations.add(keyValue);
            }

            // Случайный порядок удаления.
            Collections.shuffle(keyValues, random);

            for (int keyValue : keyValues) {
                // Узел, который лежит в bucket до удаления.
                Object binBeforeRemove = readBin(map);

                // Если в bucket уже не дерево, этот набор закончен.
                if (!isTreeNode(binBeforeRemove)) {
                    break;
                }

                // Запоминает форму дерева до удаления.
                String treeShape = describeTree(findRoot(binBeforeRemove));

                // Удаляет ключ: здесь HashMap проверяет три ссылки у корня.
                map.remove(new Key(keyValue));

                // Записывает remove в журнал.
                operations.add(-keyValue - 1);

                // Узел, который лежит в bucket после удаления.
                Object binAfterRemove = readBin(map);

                // Если в bucket обычный Node, remove() превратил дерево в цепочку.
                if (binAfterRemove != null && isPlainNode(binAfterRemove)) {
                    // Считает узлы цепочки по полю next.
                    int chainLength = countChainNodes(binAfterRemove);

                    // Учитывает эту длину в статистике.
                    chainLengthCounts[chainLength]++;

                    // Если цепочка длиннее всех прежних, запоминает этот случай.
                    if (chainLength > longestChain) {
                        longestChain = chainLength;
                        longestChainTreeShape = treeShape + "  remove " + keyValue;
                        longestChainOperations = new ArrayList<>(operations);
                    }

                    // Дерева больше нет, дальше этот набор не нужен.
                    break;
                }
            }
        }

        // Печатает условия опыта.
        System.out.println("tab.length = " + MAP_CAPACITY + ", all keys hash " + SHARED_HASH);
        System.out.println("chain length right after untreeify on remove -> count:");

        for (int chainLength = 0; chainLength < chainLengthCounts.length; chainLength++) {
            // Печатает только те длины, которые встретились.
            if (chainLengthCounts[chainLength] > 0) {
                System.out.println("  " + chainLength + " -> " + chainLengthCounts[chainLength]);
            }
        }

        // Печатает самую длинную цепочку и дерево, из которого она получилась.
        System.out.println("max chain length = " + longestChain);
        System.out.println("tree before that remove: " + longestChainTreeShape);

        // Повторяет тот же набор операций на новой HashMap.
        HashMap<Key, Integer> replayMap = new HashMap<>(MAP_CAPACITY);

        for (int operation : longestChainOperations) {
            if (operation >= 0) {
                // Неотрицательное число в журнале: put этого ключа.
                replayMap.put(new Key(operation), operation);
            } else {
                // Отрицательное число в журнале: remove ключа -operation-1.
                replayMap.remove(new Key(-operation - 1));
            }
        }

        // Показывает, что после повтора в bucket та же длинная цепочка.
        Object replayBin = readBin(replayMap);
        System.out.println("replay: bin class = " + replayBin.getClass().getSimpleName()
                + ", chain length = " + countChainNodes(replayBin));

        // Добавляет новый ключ в ту же цепочку: put видит больше 8 узлов и строит дерево.
        replayMap.put(new Key(EXTRA_KEY_VALUE), 0);
        System.out.println("after one more put: bin class = " + readBin(replayMap).getClass().getSimpleName());
    }

    // Находит закрытые поля HashMap и его узлов и разрешает читать их через reflection.
    private static void openHashMapFields() throws Exception {
        tableField = HashMap.class.getDeclaredField("table");
        tableField.setAccessible(true);

        Class<?> nodeClass = Class.forName("java.util.HashMap$Node");
        Class<?> treeNodeClass = Class.forName("java.util.HashMap$TreeNode");

        nextField = nodeClass.getDeclaredField("next");
        nextField.setAccessible(true);

        keyField = nodeClass.getDeclaredField("key");
        keyField.setAccessible(true);

        leftField = treeNodeClass.getDeclaredField("left");
        leftField.setAccessible(true);

        rightField = treeNodeClass.getDeclaredField("right");
        rightField.setAccessible(true);

        redField = treeNodeClass.getDeclaredField("red");
        redField.setAccessible(true);

        parentField = treeNodeClass.getDeclaredField("parent");
        parentField.setAccessible(true);
    }

    // Возвращает первый узел в bucket, куда попадают все ключи с hash 1.
    private static Object readBin(HashMap<?, ?> map) throws Exception {
        Object[] table = (Object[]) tableField.get(map);
        int bucketIndex = SHARED_HASH & (table.length - 1);
        return table[bucketIndex];
    }

    // true, если в bucket лежит узел красно-чёрного дерева.
    private static boolean isTreeNode(Object node) {
        return node.getClass().getSimpleName().equals("TreeNode");
    }

    // true, если в bucket лежит обычный узел цепочки.
    private static boolean isPlainNode(Object node) {
        return node.getClass().getSimpleName().equals("Node");
    }

    // Поднимается по ссылкам parent до корня дерева.
    private static Object findRoot(Object treeNode) throws Exception {
        Object current = treeNode;
        Object parent = parentField.get(current);

        while (parent != null) {
            current = parent;
            parent = parentField.get(current);
        }

        return current;
    }

    // Идёт по полю next и считает узлы цепочки.
    private static int countChainNodes(Object firstNode) throws Exception {
        int nodeCount = 0;
        Object current = firstNode;

        while (current != null) {
            nodeCount++;
            current = nextField.get(current);
        }

        return nodeCount;
    }

    // Записывает дерево строкой: (ключ цвет левое правое). R красный, B чёрный, точка — null.
    private static String describeTree(Object treeNode) throws Exception {
        if (treeNode == null) {
            return ".";
        }

        boolean isRed = (boolean) redField.get(treeNode);
        String color = isRed ? "R" : "B";
        String leftSubtree = describeTree(leftField.get(treeNode));
        String rightSubtree = describeTree(rightField.get(treeNode));

        return "(" + keyField.get(treeNode) + color + " " + leftSubtree + " " + rightSubtree + ")";
    }
}
