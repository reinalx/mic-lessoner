#!/usr/bin/env python3
"""PreToolUse hook: impide que Claude mergee PRs o escriba directamente en `main`.

Trunk-based development: todo cambio llega a `main` mediante una PR que aprueba y
mergea un humano. Este hook bloquea (exit 2) los comandos Bash que lo saltarían:

- `gh pr merge` y llamadas a la API de merge (`gh api .../merge`, `.../merges`).
- `git merge` (para actualizar una rama se usa `git rebase origin/main`).
- `git push` cuyo destino es `main`, o un `git push` sin refspec estando en `main`.

Reconoce los ejecutables por su nombre base (`/usr/bin/git` cuenta como `git`) y analiza también los comandos
envueltos en `bash -c`, `sh -c` o `zsh -c`.
"""
import json
import os
import re
import shlex
import subprocess
import sys

TRUNK = "main"
SHELLS = ("bash", "sh", "zsh")


def block(reason: str) -> None:
    print(f"Bloqueado por guard-trunk: {reason}. Los cambios llegan a `{TRUNK}` solo por PR "
          "aprobada y mergeada por un humano (ver CLAUDE.md).", file=sys.stderr)
    sys.exit(2)


def current_branch() -> str:
    try:
        return subprocess.run(["git", "rev-parse", "--abbrev-ref", "HEAD"],
                              capture_output=True, text=True, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return ""


def targets_trunk(refspec: str) -> bool:
    destination = refspec.lstrip("+").split(":")[-1]
    return destination in (TRUNK, f"refs/heads/{TRUNK}")


def check_push(args: list[str]) -> None:
    positional = [a for a in args if not a.startswith("-")]
    if "--all" in args or "--mirror" in args:
        block("`git push --all/--mirror` también empuja `main`")
    refspecs = positional[1:]  # el primero es el remoto
    if any(targets_trunk(r) for r in refspecs):
        block("`git push` hacia `main`")
    if not refspecs and current_branch() == TRUNK:
        block("`git push` estando en `main`")


def check_segment(tokens: list[str]) -> None:
    if not tokens:
        return
    command, args = os.path.basename(tokens[0]), tokens[1:]
    if command in SHELLS and "-c" in args[:-1]:
        check_command(args[args.index("-c") + 1])
    elif command == "git":
        while args and args[0].startswith("-"):  # opciones globales: git -C dir, git -c k=v
            args = args[2:] if args[0] in ("-C", "-c") else args[1:]
        if args and args[0] == "merge":
            block("`git merge` (usa `git rebase origin/main` para actualizar la rama)")
        if args and args[0] == "push":
            check_push(args[1:])
    elif command == "gh" and args[:2] == ["pr", "merge"]:
        block("`gh pr merge`")
    elif command == "gh" and args[:1] == ["api"] and any(re.search(r"/merges?\b", a) for a in args):
        block("merge mediante la API de GitHub")


PREFIXES = ("sudo", "env", "command", "exec", "nohup", "time")
SUBSTITUTIONS = re.compile(r"\$\(([^()]*)\)|`([^`]*)`")


def tokenize(command: str) -> list[str]:
    """Shell-like tokens: quotes are respected and operators (`&&`, `;`, `|`…) are tokens of their own."""
    lexer = shlex.shlex(command, posix=True, punctuation_chars=True)
    lexer.whitespace_split = True
    try:
        return list(lexer)
    except ValueError:  # unbalanced quotes: fall back to a rough split without quote characters
        return [token.strip("\"'") for token in re.split(r"\s+|(&&|\|\||;|\|)", command) if token]


def is_operator(token: str) -> bool:
    return all(char in "();<>|&" for char in token)


def check_command(command: str) -> None:
    for substitution in SUBSTITUTIONS.finditer(command):
        check_command(substitution.group(1) or substitution.group(2) or "")
    segment: list[str] = []
    for token in [*tokenize(command), ";"]:
        if not is_operator(token):
            segment.append(token)
            continue
        while segment and ("=" in segment[0] or os.path.basename(segment[0]) in PREFIXES):
            segment = segment[1:]
        check_segment(segment)
        segment = []


def main() -> None:
    payload = json.load(sys.stdin)
    check_command(payload.get("tool_input", {}).get("command", ""))


if __name__ == "__main__":
    main()
