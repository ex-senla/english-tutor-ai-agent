package com.hydroyura.eta.chatbot.view;

public final class Callbacks {

    // ---- prefix ----
    public static final String STUDENT = "student";

    public static final String ACTION = "action";

    public static final String POS = "pos";

    public static final String LEVEL = "level";

    public static final String LEVEL_CHANGE = "levelchange";

    public static final String STUDENT_DELETE = "studentdel";

    public static final String STUDENT_DELETE_CONFIRM = "studentdelok";

    public static final String NEW_STUDENT = "newstudent";

    public static final String TRANSLATION = "translation";

    public static final String WORD_DICTIONARY_PAGE = "wdpg";

    public static final String WORD_DICTIONARY_PDF = "wdpdf";

    public static final String WORD_RESET = "wdreset";

    public static final String WORD_DICTIONARY_BACK = "wdback";

    public static final String EXERCISE_WORD = "exword";

    public static final String EXERCISE_WORD_FILTER = "exfilter";

    public static final String EXERCISE_WORD_PAGE = "expg";

    public static final String EXERCISE_WORD_DONE = "exdone";

    public static final String EXERCISE_WORD_CONTINUE = "excont";

    public static final String EXERCISE_WORD_ALERT_BACK = "exback";

    public static final String EXERCISE_WORD_SELECTION_BACK = "exselback";

    public static final String EXERCISE_REVIEW = "exreview";

    public static final String EXERCISE_REVIEW_APPROVE = "approve";

    public static final String EXERCISE_REVIEW_REMARK = "remark";

    public static final String EXERCISE_REVIEW_GOOD = "good";

    public static final String EXERCISE_REVIEW_BAD = "bad";

    public static final String TOPIC_NAV = "topicnav";

    public static final String TOPIC = "topic";

    public static final String TOPIC_SEARCH = "topicsearch";

    public static final String TOPIC_SELF = "topicself";

    public static final String TOPIC_PAGE = "topicpg";

    public static final String TOPIC_CONFIRM = "topicconfirm";

    public static final String TOPIC_CATALOG = "topiccatalog";

    public static final String TOPIC_SKIP = "topicskip";

    public static final String POS_CHANGE = "poschange";

    public static final String DEDUP = "dedup";

    public static final String LESSON = "lesson";

    // ---- account / support / admin - prefix ----
    public static final String ACCOUNT = "account";

    public static final String SUPPORT = "support";

    public static final String ADMIN = "adm";

    // ---- student review (к повторению) - prefix (#102) ----
    public static final String REVIEW = "review";

    public static final String REVIEW_OPEN = "open";

    /** Составной префикс пагинации экрана к повторению ({@code review:page:prev|next}). */
    public static final String REVIEW_PAGE = "review:page";

    /** Payload-токен страницы экрана к повторению (вторая часть {@code review:page:<dir>}). */
    public static final String REVIEW_PAGE_TOKEN = "page";

    public static final String REVIEW_NOW = "now";

    public static final String REVIEW_BACK = "back";

    // ---- student progress - prefix (#104) ----
    public static final String PROGRESS = "progress";

    public static final String PROGRESS_PERIOD = "prperiod";

    public static final String PROGRESS_PAGE = "prpg";

    public static final String PROGRESS_LESSON = "prlesson";

    public static final String PROGRESS_PDF = "prpdf";

    public static final String PROGRESS_BACK = "prback";

    // ---- learning videos (обучающие ролики) - prefix (#113) ----
    public static final String VIDEOS = "videos";

    // ---- any ----
    public static final String BACK = "back";

    public static final String EXERCISE = "exercise";

    public static final String DETAILS = "details";

    public static final String PREV = "prev";

    public static final String NEXT = "next";

    // ---- payload ----
    public static final String FILL_IN_THE_BLANK = "fillintheblank";

    public static final String MULTIPLE_CHOICE = "multiplechoice";

    public static final String MATCHING = "matching";

    public static final String SENTENCE_TRANSFORMATION = "sentencetransformation";

    public static final String OPEN_CLOZE = "opencloze";

    public static final String START_LESSON = "startlesson";

    public static final String RESUME = "resume";

    public static final String FINISH = "finish";

    public static final String MAIN = "main";

    public static final String NOUN = "noun";

    public static final String VERB = "verb";

    public static final String ADJECTIVE = "adjective";

    public static final String OWN = "own";

    public static final String EXPRESSION = "expression";

    public static final String TOPIC_CONFIRM_USE = "use";

    public static final String TOPIC_CONFIRM_REENTER = "reenter";

    public static final String TOPIC_CONFIRM_BACK = "back";

    public static final String DICTIONARY = "dictionary";

    public static final String WORD_FILTER_IN_PROGRESS = "inprogress";

    public static final String WORD_FILTER_NEW = "new";

    public static final String WORD_FILTER_LEARNED = "learned";

    public static final String WORD_FILTER_ALL = "all";

    public static final String DEDUP_UPDATE = "update";

    public static final String DEDUP_SKIP = "skip";

    // ---- account / support / admin - payload ----
    public static final String SUBSCRIPTIONS = "subs";

    public static final String ONBOARDING = "onboarding";

    public static final String PROFILE = "profile";

    public static final String TEACHERS = "teachers";

    public static final String THREADS = "threads";

    public static final String FEEDBACK = "feedback";

    public static final String THREAD = "thread";

    public static final String CLOSE_THREAD = "closethread";

    public static final String TEACHER = "teacher";

    public static final String MENU = "menu";

    // ---- main menu quick buttons (#128) ----
    public static final String MAIN_MENU = "mainmenu";

    public static final String MAIN_MENU_LIST = "list";

    public static final String MAIN_MENU_NEW = "new";

    public static final String MAIN_MENU_FIND = "find";

    public static final String MAIN_MENU_ACCOUNT = "account";

}
