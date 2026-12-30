package rift;

final class Ui {
    private static volatile boolean russian;
    static void select(String code){russian="ru".equalsIgnoreCase(code);}
    static String text(String en,String ru){return russian?ru:en;}
    static String code(){return russian?"ru":"en";}
}
