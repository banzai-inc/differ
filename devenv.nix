{ pkgs, ... }:

{
  # Clojure toolchain, as in banzai-polylith's devenv.nix, minus everything
  # the differ does not use (databases, JS, AWS, proxy, sandbox).
  packages = with pkgs; [
    clojure
    leiningen   # project.clj and .gitlab-ci.yml drive tests through lein
    clj-kondo
    cljfmt
    clojure-lsp
    babashka
  ];

  languages.java = {
    enable = true;
    jdk.package = pkgs.jdk;
  };

  env.ENV = "development";
}
