

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.io.Serializable;
import java.util.*;

public class Test extends JFrame {

    // ======= MAIN DATA STRUCTURES =======
    private DefaultListModel<Task> pendingTasksModel = new DefaultListModel<>();     // holds pending tasks
    private DefaultListModel<Task> completedTasksModel = new DefaultListModel<>();   // holds completed tasks

    private JList<Task> pendingList = new JList<>(pendingTasksModel);      // GUI list (pending)
    private JList<Task> completedList = new JList<>(completedTasksModel);  // GUI list (completed)

    private JTextField searchField;               // search input
    private JComboBox<String> categorySelector;   // dropdown for categories

    private Map<String, String[]> taskCategories = new HashMap<>();        // predefined group of tasks

    private final TaskQueue processingQueue = new TaskQueue();   // FIFO processing queue
    private final TaskStack taskStack = new TaskStack();         // LIFO stack

    private JLabel queueStatusLabel;   // shows queue size and next task
    private JLabel stackStatusLabel;   // shows stack size and top task

    // GUI CONSTRUCTOR (build interface)
    public Test() {
        setTitle("Task Manager");
        setSize(1000, 600);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // ===== default task category presets =====
        taskCategories.put("Frontend", new String[]{"Design Layout", "HTML Structure", "CSS Styling", "JavaScript Interactions"});
        taskCategories.put("Backend", new String[]{"Setup Server", "API", "Authentication", "Logic"});
        taskCategories.put("Database", new String[]{"Design Schema", "Create Tables", "Relations", "Data Seeding"});
        taskCategories.put("Testing", new String[]{"Unit Tests", "Integration Tests", "Fix Bugs", "Deployment"});

        setupLists();        // pending/completed JList visuals + behaviors
        setupTopPanel();     // search box + Add button
        setupRightPanel();   // delete/complete/push/pop/queue buttons
        setupBottomPanel();  // category dropdown auto-add

        // center - split panel for pending vs completed tasks
        JPanel center = new JPanel(new GridLayout(1, 2, 10, 10));
        center.add(new JScrollPane(pendingList));
        center.add(new JScrollPane(completedList));
        add(center, BorderLayout.CENTER);

        updateFlowStatus(); // show initial queue/stack status
    }

    // ----------------------------------------------------------------------
    // LIST APPEARANCE AND SHORTCUTS
    private void setupLists() {
        pendingList.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        completedList.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        pendingList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        completedList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);

        // show ✔ on completed tasks
        completedList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                label.setText("✔ " + value.toString());
                if (!isSelected) label.setForeground(new Color(0, 128, 0));
                return label;
            }
        });

        // double-click to edit in pending list
        pendingList.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int idx = pendingList.locationToIndex(e.getPoint());
                    if (idx != -1) editTaskDialog(idx);
                }
            }
        });

        // DEL key to delete pending directly
        pendingList.addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE) deleteSelected();
            }
        });
    }

    // ----------------------------------------------------------------------
    // TOP panel = search bar + Add New Task
    private void setupTopPanel() {
        JPanel searchPanel = new JPanel(new BorderLayout(5, 5));
        searchField = new JTextField("Search tasks...");
        searchField.setForeground(Color.GRAY);

        // placeholder behavior
        searchField.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (searchField.getText().equals("Search tasks...")) {
                    searchField.setText("");
                    searchField.setForeground(Color.BLACK);
                }
            }
            public void focusLost(FocusEvent e) {
                if (searchField.getText().isEmpty()) {
                    searchField.setText("Search tasks...");
                    searchField.setForeground(Color.GRAY);
                }
            }
        });

        // live filter
        searchField.addKeyListener(new KeyAdapter() {
            public void keyReleased(KeyEvent e) {
                filterTasks();
            }
        });

        JButton clearBtn = new JButton("X");
        clearBtn.addActionListener(e -> {
            searchField.setText("");
            filterTasks();
        });

        searchField.setBorder(BorderFactory.createCompoundBorder(new LineBorder(Color.LIGHT_GRAY, 1, true), new EmptyBorder(5, 10, 5, 10)));

        searchPanel.add(searchField, BorderLayout.CENTER);
        searchPanel.add(clearBtn, BorderLayout.EAST);

        JButton addButton = new JButton("Add Task");
        addButton.addActionListener(e -> addTaskDialog());

        JPanel top = new JPanel(new BorderLayout(8, 8));
        top.add(searchPanel, BorderLayout.CENTER);
        top.add(addButton, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);
    }

    // ----------------------------------------------------------------------
    // RIGHT side buttons (actions) + Status
    private void setupRightPanel() {
        JPanel btns = new JPanel(new GridLayout(0, 1, 6, 6));
        btns.setBorder(new EmptyBorder(6, 6, 6, 6));

        JButton deleteBtn   = new JButton("Delete");
        JButton completeBtn = new JButton("Complete");
        JButton pushBtn     = new JButton("Push to Stack");
        JButton popBtn      = new JButton("Pop From Stack");
        JButton processBtn  = new JButton("Process Next (Queue)");

        deleteBtn.addActionListener(e->deleteSelected());      // remove
        completeBtn.addActionListener(e->completeSelected());  // mark as Done
        pushBtn.addActionListener(e->pushSelectedToStack());   // LIFO add
        popBtn.addActionListener(e->popFromStack());           // LIFO remove
        processBtn.addActionListener(e->processNextFromQueue());// FIFO remove

        btns.add(deleteBtn); btns.add(completeBtn);
        btns.add(new JSeparator());
        btns.add(pushBtn); btns.add(popBtn); btns.add(processBtn);

        queueStatusLabel = new JLabel();
        stackStatusLabel = new JLabel();

        JPanel stat = new JPanel(new GridLayout(2,1));
        stat.setBorder(new TitledBorder("Task Flow Status"));
        stat.add(queueStatusLabel);
        stat.add(stackStatusLabel);

        JPanel right = new JPanel(new BorderLayout(6,6));
        right.add(btns,BorderLayout.CENTER);
        right.add(stat,BorderLayout.SOUTH);
        add(right,BorderLayout.EAST);
    }

    // ----------------------------------------------------------------------
    // bottom = category quick-add
    private void setupBottomPanel() {
        categorySelector = new JComboBox<>(taskCategories.keySet().toArray(new String[0]));
        JButton addCat = new JButton("Add Category");
        addCat.addActionListener(e -> addCategoryTasks());

        JPanel p = new JPanel(new BorderLayout(5,5));
        p.add(categorySelector,BorderLayout.CENTER);
        p.add(addCat,BorderLayout.EAST);
        add(p,BorderLayout.SOUTH);
    }

    // ----------------------------------------------------------------------
    // Opens pop-up window for adding a new Task
    private void addTaskDialog(){
        JDialog d = new JDialog(this,"Add New Task",true);
        d.setSize(420,280);
        d.setLocationRelativeTo(this);

        JTextField name = new JTextField();
        name.setBorder(new TitledBorder("Task Name"));

        JTextArea desc = new JTextArea(4,20);
        desc.setLineWrap(true);
        desc.setWrapStyleWord(true);
        desc.setBorder(new TitledBorder("Description"));

        JComboBox<String> prio = new JComboBox<>(new String[]{"Low","Medium","High"});

        JButton add = new JButton("Add");
        add.addActionListener(e->{
            String nm=name.getText().trim();
            if(nm.isEmpty()){ JOptionPane.showMessageDialog(d,"Enter name"); return;}
            Task t = new Task(nm, desc.getText(), (String) prio.getSelectedItem());
            pendingTasksModel.addElement(t);
            sortTasksByPriority(pendingTasksModel);
            processingQueue.enqueue(t); // FIFO insert
            updateFlowStatus();
            d.dispose();
        });

        JButton cancel=new JButton("Cancel");
        cancel.addActionListener(e->d.dispose());

        JPanel center=new JPanel(new BorderLayout(8,8));
        center.add(name,BorderLayout.NORTH);
        center.add(new JScrollPane(desc),BorderLayout.CENTER);
        center.add(prio,BorderLayout.SOUTH);

        JPanel bottom=new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.add(cancel); bottom.add(add);

        d.add(center,BorderLayout.CENTER);
        d.add(bottom,BorderLayout.SOUTH);
        d.setVisible(true);
    }

    // Opens pop-up to edit an existing task
    private void editTaskDialog(int idx){
        Task old= pendingTasksModel.get(idx);
        JDialog d=new JDialog(this,"Edit Task",true);
        d.setSize(420,280);
        d.setLocationRelativeTo(this);

        JTextField name=new JTextField(old.name);
        name.setBorder(new TitledBorder("Task Name"));

        JTextArea desc = new JTextArea(old.description,4,20);
        desc.setLineWrap(true); desc.setWrapStyleWord(true);

        JComboBox<String> prio= new JComboBox<>(new String[]{"Low","Medium","High"});
        prio.setSelectedItem(old.priority);

        JButton save=new JButton("Save");
        save.addActionListener(e->{
            if(name.getText().trim().isEmpty()){JOptionPane.showMessageDialog(d,"Enter name");return;}
            Task t=new Task(name.getText(),desc.getText(),(String)prio.getSelectedItem());
            pendingTasksModel.set(idx,t);
            processingQueue.replaceFirst(old,t);
            taskStack.replaceFirst(old,t);
            sortTasksByPriority(pendingTasksModel);
            updateFlowStatus(); d.dispose();
        });

        JButton cancel=new JButton("Cancel");
        cancel.addActionListener(e->d.dispose());

        JPanel center=new JPanel(new BorderLayout(8,8));
        center.add(name,BorderLayout.NORTH);
        center.add(new JScrollPane(desc),BorderLayout.CENTER);
        center.add(prio,BorderLayout.SOUTH);

        JPanel bot=new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bot.add(cancel); bot.add(save);

        d.add(center,BorderLayout.CENTER);
        d.add(bot,BorderLayout.SOUTH);
        d.setVisible(true);
    }

    // ----------------------------------------------------------------------
    // Remove selected tasks from lists, queue, stack
    private void deleteSelected(){
        for(Task t: new ArrayList<>(pendingList.getSelectedValuesList())){
            pendingTasksModel.removeElement(t);
            processingQueue.remove(t);
            taskStack.remove(t);
        }
        for(Task t: new ArrayList<>(completedList.getSelectedValuesList())){
            completedTasksModel.removeElement(t);
        }
        updateFlowStatus();
    }

    // Mark selected pending tasks as completed
    private void completeSelected(){
        for(Task t: new ArrayList<>(pendingList.getSelectedValuesList())){
            pendingTasksModel.removeElement(t);
            completedTasksModel.addElement(t);
            processingQueue.remove(t);
            taskStack.remove(t);
        }
        sortTasksByPriority(completedTasksModel);
        updateFlowStatus();
    }

    // Creates all tasks inside selected category (Medium prio)
    private void addCategoryTasks(){
        String cat=(String)categorySelector.getSelectedItem();
        if(cat!=null){
            for(String n: taskCategories.get(cat)){
                Task t=new Task(n,"Auto-added from "+cat,"Medium");
                pendingTasksModel.addElement(t);
                processingQueue.enqueue(t);
            }
            sortTasksByPriority(pendingTasksModel);
            updateFlowStatus();
        }
    }

    // Send selected pending tasks to Stack (LIFO)
    private void pushSelectedToStack(){
        for(Task t: pendingList.getSelectedValuesList()){
            taskStack.push(t);
        }
        updateFlowStatus();
    }

    // Pop top of stack and complete it
    private void popFromStack(){
        Task t=taskStack.pop();
        if(t==null){JOptionPane.showMessageDialog(this,"Stack empty");return;}
        pendingTasksModel.removeElement(t);
        processingQueue.remove(t);
        completedTasksModel.addElement(t);
        sortTasksByPriority(completedTasksModel);
        updateFlowStatus();
    }

    // Dequeue from queue and complete it
    private void processNextFromQueue(){
        Task t=processingQueue.dequeue();
        if(t==null){JOptionPane.showMessageDialog(this,"Queue empty");return;}
        pendingTasksModel.removeElement(t);
        taskStack.remove(t);
        completedTasksModel.addElement(t);
        sortTasksByPriority(completedTasksModel);
        updateFlowStatus();
    }

    // filter/search pending tasks by keyword
    private void filterTasks(){
        String k=searchField.getText().toLowerCase();
        if(k.equals("search tasks...")||k.isEmpty()){
            pendingList.setModel(pendingTasksModel);
            return;
        }
        DefaultListModel<Task> f=new DefaultListModel<>();
        for(int i=0;i<pendingTasksModel.size();i++){
            Task t=pendingTasksModel.get(i);
            if(t.matches(k)) f.addElement(t);
        }
        pendingList.setModel(f);
    }

    // update queue/stack status labels
    private void updateFlowStatus(){
        Task q=processingQueue.peek();
        Task s=taskStack.peek();
        queueStatusLabel.setText("Queue: "+processingQueue.size()+" | Next: "+(q==null?"(none)":q.brief()));
        stackStatusLabel.setText("Stack: "+taskStack.size()+" | Top: "+(s==null?"(none)":s.brief()));
    }

    // sort High > Medium > Low
    private void sortTasksByPriority(DefaultListModel<Task> model){
        List<Task> list=Collections.list(model.elements());
        list.sort(Comparator.comparingInt(t-> t.priority.equals("High")?0 : t.priority.equals("Medium")?1 :2));
        model.clear();
        for(Task t:list) model.addElement(t);
    }

    // ----------------------------------------------------------------------
    // INTERNAL DATA MODELS
    public static class Task implements Serializable {
        public final String name, description, priority;
        public Task(String n,String d,String p){
            name=n; description=d==null?"":d; priority=p==null?"Medium":p;
        }
        public boolean matches(String keyword){
            String k=keyword.toLowerCase();
            return name.toLowerCase().contains(k) || description.toLowerCase().contains(k) || priority.toLowerCase().contains(k);
        }
        public String brief(){ return "["+priority+"] "+name; }
        public String toString(){ return "["+priority+"] "+name; }
    }

    public static class TaskQueue {
        private final LinkedList<Task> list=new LinkedList<>();
        public void   enqueue(Task t){ list.addLast(t); }
        public Task   dequeue(){ return list.isEmpty()?null:list.removeFirst(); }
        public Task   peek(){ return list.isEmpty()?null:list.getFirst(); }
        public void   remove(Task t){ list.remove(t); }
        public void   replaceFirst(Task o,Task n){ int i=list.indexOf(o); if(i!=-1) list.set(i,n); }
        public int    size(){ return list.size(); }
    }
    public static class TaskStack {
        private final LinkedList<Task> list=new LinkedList<>();
        public void push(Task t){ list.addFirst(t); }
        public Task pop(){ return list.isEmpty()?null:list.removeFirst(); }
        public Task peek(){ return list.isEmpty()?null:list.getFirst(); }
        public void remove(Task t){ list.remove(t); }
        public void replaceFirst(Task o,Task n){ int i=list.indexOf(o); if(i!=-1) list.set(i,n); }
        public int size(){ return list.size(); }
    }

    // ---------------------------MAIN-------------------------------------------
 
    public static void main(String[] args){
        SwingUtilities.invokeLater(() -> new Test().setVisible(true));
    }
}
