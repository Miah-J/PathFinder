import re


def app_catalog(path="../app/src/main/java/ke/ac/strathmore/pathfinder/data/SkillCatalog.kt"):
    """{column: [options]} and [education survey values], parsed without tripping over ')' inside names."""
    kt = open(path, encoding="utf-8").read()
    section = kt.split("val categories")[1].split("val education")[0]
    cats = {}
    for block in section.split("Category(")[1:]:
        strings = re.findall(r'"([^"]*)"', block)
        cats[strings[1]] = strings[3:]                # key, column, label, then the options
    edu = re.findall(r'Education\("\w+", "[^"]+", "([^"]+)"\)', kt)
    return cats, edu
