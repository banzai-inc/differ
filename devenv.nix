{ pkgs, ... }:

{
  # Clojure toolchain for developing the differ.
  packages = with pkgs; [
    clojure
    leiningen   # project.clj drives tests through lein
    clj-kondo
    clojure-lsp
  ];

  languages.java = {
    enable = true;
    jdk.package = pkgs.jdk;
  };
}
